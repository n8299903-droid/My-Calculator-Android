import ast
import operator as op

from kivy.app import App
from kivy.core.window import Window
from kivy.metrics import dp
from kivy.uix.boxlayout import BoxLayout
from kivy.uix.button import Button
from kivy.uix.label import Label
from kivy.uix.gridlayout import GridLayout


Window.clearcolor = (0.055, 0.045, 0.085, 1)

_ALLOWED = {
    ast.Add: op.add,
    ast.Sub: op.sub,
    ast.Mult: op.mul,
    ast.Div: op.truediv,
    ast.Pow: op.pow,
    ast.USub: op.neg,
    ast.UAdd: op.pos,
    ast.Mod: op.mod,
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

    tree = ast.parse(expression, mode="eval")
    return evaluate(tree)


class CalculatorApp(App):
    def build(self):
        self.title = "Калькулятор"
        self.expression = ""

        root = BoxLayout(
            orientation="vertical",
            padding=dp(12),
            spacing=dp(10),
        )

        self.display = Label(
            text="0",
            font_size="42sp",
            color=(1, 1, 1, 1),
            halign="right",
            valign="middle",
            size_hint_y=0.28,
            text_size=(Window.width - dp(36), None),
        )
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
            grid = GridLayout(
                cols=len(row),
                spacing=dp(7),
                size_hint_y=0.12 if len(row) == 1 else 0.14,
            )
            for caption in row:
                is_action = caption in ("C", "⌫", "=")
                button = Button(
                    text=caption,
                    font_size="25sp",
                    bold=True,
                    background_normal="",
                    background_color=(
                        (0.48, 0.22, 0.78, 1) if caption == "="
                        else (0.25, 0.16, 0.38, 1) if is_action
                        else (0.13, 0.11, 0.19, 1)
                    ),
                    color=(1, 1, 1, 1),
                )
                button.bind(on_release=self.on_button)
                grid.add_widget(button)
            root.add_widget(grid)

        return root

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
                expr = (
                    self.expression
                    .replace("×", "*")
                    .replace("÷", "/")
                    .replace("−", "-")
                    .replace("%", "/100")
                )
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


if __name__ == "__main__":
    CalculatorApp().run()
