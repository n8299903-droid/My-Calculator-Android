import ast
import base64
import json
import mimetypes
import os
import operator as op
import threading
import urllib.error
import urllib.request

from kivy.app import App
from kivy.clock import Clock
from kivy.core.window import Window
from kivy.metrics import dp
from kivy.storage.jsonstore import JsonStore
from kivy.uix.boxlayout import BoxLayout
from kivy.uix.button import Button
from kivy.uix.label import Label
from kivy.uix.textinput import TextInput
from kivy.uix.gridlayout import GridLayout
from kivy.uix.scrollview import ScrollView

Window.clearcolor = (0.055, 0.045, 0.085, 1)

_ALLOWED = {
    ast.Add: op.add, ast.Sub: op.sub, ast.Mult: op.mul,
    ast.Div: op.truediv, ast.Pow: op.pow, ast.USub: op.neg,
    ast.UAdd: op.pos, ast.Mod: op.mod,
}


def safe_calculate(expression):
    def evaluate(node):
        if isinstance(node, ast.Expression):
            return evaluate(node.body)
        if isinstance(node, ast.Constant) and type(node.value) in (int, float):
            return node.value
        if isinstance(node, ast.BinOp) and type(node.op) in _ALLOWED:
            left, right = evaluate(node.left), evaluate(node.right)
            if isinstance(node.op, ast.Pow) and abs(right) > 10:
                raise ValueError("Слишком большая степень")
            result = _ALLOWED[type(node.op)](left, right)
            if abs(result) > 1e100:
                raise ValueError("Слишком большое число")
            return result
        if isinstance(node, ast.UnaryOp) and type(node.op) in _ALLOWED:
            return _ALLOWED[type(node.op)](evaluate(node.operand))
        raise ValueError("Недопустимое выражение")
    return evaluate(ast.parse(expression, mode="eval"))


class CalculatorApp(App):
    def build(self):
        self.title = "калькулятор"
        self.expression = ""
        self.image_bytes = None
        self.image_mime = None
        self.settings_store = JsonStore(os.path.join(self.user_data_dir, "settings.json"))
        saved_key = self.settings_store.get("api")["key"] if self.settings_store.exists("api") else ""

        scroll = ScrollView(do_scroll_x=False)
        root = BoxLayout(orientation="vertical", padding=dp(12), spacing=dp(9),
                         size_hint_y=None)
        root.bind(minimum_height=root.setter("height"))
        scroll.add_widget(root)

        heading = Label(text="[b]КАЛЬКУЛЯТОР[/b]", markup=True,
                        font_size="23sp", size_hint_y=None, height=dp(42),
                        color=(0.85, 0.7, 1, 1))
        root.add_widget(heading)

        self.display = Label(text="0", font_size="38sp", halign="right",
                             valign="middle", size_hint_y=None, height=dp(85),
                             color=(1, 1, 1, 1))
        self.display.bind(size=lambda obj, val: setattr(obj, "text_size", val))
        root.add_widget(self.display)

        buttons = [
            ["C", "⌫", "(", ")"],
            ["7", "8", "9", "÷"],
            ["4", "5", "6", "×"],
            ["1", "2", "3", "−"],
            ["0", ".", "%", "+"],
            ["="],
        ]
        for row in buttons:
            grid = GridLayout(cols=len(row), spacing=dp(6),
                              size_hint_y=None, height=dp(54))
            for caption in row:
                action = caption in ("C", "⌫", "=")
                color = ((0.48, 0.22, 0.78, 1) if caption == "=" else
                         (0.25, 0.16, 0.38, 1) if action else
                         (0.13, 0.11, 0.19, 1))
                btn = Button(text=caption, font_size="23sp", bold=True,
                             background_normal="", background_color=color)
                btn.bind(on_release=self.on_button)
                grid.add_widget(btn)
            root.add_widget(grid)

        sep = Label(text="[b]ИИ-ПОМОЩНИК[/b]", markup=True,
                    font_size="20sp", color=(0.85, 0.7, 1, 1),
                    size_hint_y=None, height=dp(48))
        root.add_widget(sep)

        self.key_input = TextInput(
            text=saved_key, hint_text="Вставь API-ключ", password=True,
            multiline=False, size_hint_y=None, height=dp(48),
            background_color=(0.13, 0.11, 0.19, 1),
            foreground_color=(1, 1, 1, 1), hint_text_color=(0.65, 0.6, 0.7, 1))
        root.add_widget(self.key_input)

        self.question = TextInput(
            hint_text="Напиши вопрос или задачу по фото…",
            multiline=True, size_hint_y=None, height=dp(100),
            background_color=(0.13, 0.11, 0.19, 1),
            foreground_color=(1, 1, 1, 1), hint_text_color=(0.65, 0.6, 0.7, 1))
        root.add_widget(self.question)

        actions = BoxLayout(size_hint_y=None, height=dp(48), spacing=dp(8))
        photo_btn = Button(text="Выбрать фото", background_normal="",
                           background_color=(0.25, 0.16, 0.38, 1))
        photo_btn.bind(on_release=self.choose_photo)
        ask_btn = Button(text="Спросить ИИ", background_normal="",
                         background_color=(0.48, 0.22, 0.78, 1))
        ask_btn.bind(on_release=self.ask_ai)
        actions.add_widget(photo_btn)
        actions.add_widget(ask_btn)
        root.add_widget(actions)

        self.photo_status = Label(text="Фото не выбрано", size_hint_y=None,
                                  height=dp(28), color=(0.75, 0.7, 0.8, 1))
        root.add_widget(self.photo_status)

        self.ai_result = Label(text="Ответ ИИ появится здесь.",
                               size_hint_y=None, height=dp(150),
                               halign="left", valign="top",
                               color=(1, 1, 1, 1))
        self.ai_result.bind(width=lambda obj, val: setattr(obj, "text_size", (val, None)))
        self.ai_result.bind(texture_size=lambda obj, val: setattr(obj, "height", max(dp(150), val[1] + dp(20))))
        root.add_widget(self.ai_result)
        return scroll

    def refresh(self):
        self.display.text = self.expression or "0"

    def on_button(self, button):
        value = button.text
        if value == "C":
            self.expression = ""
        elif value == "⌫":
            self.expression = self.expression[:-1]
        elif value == "=":
            if not self.expression:
                return
            try:
                expr = (self.expression.replace("×", "*").replace("÷", "/")
                        .replace("−", "-").replace("%", "/100"))
                answer = safe_calculate(expr)
                if isinstance(answer, float) and answer.is_integer():
                    answer = int(answer)
                self.expression = str(answer)
            except ZeroDivisionError:
                self.expression = "На ноль нельзя"
            except Exception:
                self.expression = "Ошибка"
        else:
            if self.expression in ("Ошибка", "На ноль нельзя"):
                self.expression = ""
            self.expression += value
        self.refresh()

    def choose_photo(self, *_):
        try:
            from plyer import filechooser
            filechooser.open_file(on_selection=self.on_photo_selected,
                                  filters=["*.png", "*.jpg", "*.jpeg", "*.webp"])
        except Exception as exc:
            self.photo_status.text = "Не удалось открыть галерею: " + str(exc)

    def on_photo_selected(self, selection):
        if not selection:
            return
        path = selection[0]
        try:
            with open(path, "rb") as photo:
                self.image_bytes = photo.read()
            self.image_mime = mimetypes.guess_type(path)[0] or "image/jpeg"
            self.photo_status.text = "Фото выбрано: " + path.split("/")[-1]
        except Exception as exc:
            self.image_bytes = None
            self.photo_status.text = "Ошибка чтения фото: " + str(exc)

    def ask_gemini(self, *_):
        key = self.key_input.text.strip()
        prompt = self.question.text.strip() or "Реши задачу на изображении и объясни решение по шагам."
        if not key:
            self.ai_result.text = "Сначала вставь API-ключ."
            return
        self.settings_store.put("api", key=key)
        self.ai_result.text = "ИИ думает…"
        threading.Thread(target=self._deepseek_request,
                         args=(key, prompt, self.image_bytes, self.image_mime),
                         daemon=True).start()

    def _deepseek_request(self, key, prompt, image_bytes, image_mime):
        try:
            user_content = prompt
            if image_bytes:
                mime = image_mime or "image/jpeg"
                encoded = base64.b64encode(image_bytes).decode("ascii")
                user_content = [
                    {"type": "text", "text": prompt},
                    {"type": "image_url", "image_url": {"url": f"data:{mime};base64,{encoded}"}}
                ]
            payload = json.dumps({
                "model": "deepseek-v4.1-flash-1017",
                "messages": [
                    {"role": "system", "content": "Ты русскоязычный помощник. Отвечай по-русски, объясняй решения понятно и по шагам. Если задание по английскому, сохрани нужные английские ответы и добавь русский перевод."},
                    {"role": "user", "content": user_content}
                ],
                "temperature": 0.2,
                "max_tokens": 2200
            }).encode("utf-8")
            request = urllib.request.Request(
                "https://api.aijuju.rest/v1/chat/completions",
                data=payload,
                headers={"Content-Type": "application/json", "Authorization": "Bearer " + key},
                method="POST")
            with urllib.request.urlopen(request, timeout=90) as response:
                data = json.loads(response.read().decode("utf-8"))
            message = data["choices"][0]["message"]
            answer = message.get("content", "")
            if isinstance(answer, list):
                answer = "\n".join(part.get("text", "") for part in answer if isinstance(part, dict))
            text = answer.strip() or "ИИ не вернул текстовый ответ."
            Clock.schedule_once(lambda dt: self._show_ai(text), 0)
        except urllib.error.HTTPError as exc:
            detail = exc.read().decode("utf-8", "replace")[:700]
            Clock.schedule_once(lambda dt, msg=f"Ошибка API {exc.code}: {detail}": self._show_ai(msg), 0)
        except Exception as exc:
            msg = "Не удалось связаться с ИИ: " + str(exc)
            Clock.schedule_once(lambda dt, msg=msg: self._show_ai(msg), 0)

    def _show_ai(self, answer):
        self.ai_result.text = answer


if __name__ == "__main__":
    CalculatorApp().run()
