package com.n8299903droid.calculator;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int PICK_IMAGE = 41;
    private static final int BG = Color.rgb(15, 11, 25);
    private static final int PANEL = Color.rgb(30, 22, 46);
    private static final int PURPLE = Color.rgb(130, 67, 220);
    private static final int TEXT = Color.WHITE;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private TextView display, photoLabel, answer;
    private LinearLayout aiPanel;
    private EditText geminiKey, openaiKey, prompt;
    private String expression = "";
    private Uri selectedImage;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(0);
        buildUi();
    }

    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + 0.5f); }
    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    private TextView label(String text, int size) {
        TextView t = new TextView(this);
        t.setText(text); t.setTextColor(TEXT); t.setTextSize(size);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    private EditText field(String hint, boolean secret) {
        EditText e = new EditText(this);
        e.setSingleLine(!hint.startsWith("Напиши"));
        e.setHint(hint); e.setTextColor(TEXT); e.setHintTextColor(0xffa99bbd);
        e.setTextSize(15); e.setPadding(dp(12), dp(8), dp(12), dp(8));
        e.setBackgroundColor(PANEL);
        if (secret) e.setInputType(129);
        return e;
    }
    private Button button(String text, int color, Runnable action) {
        Button b = new Button(this);
        b.setText(text); b.setTextColor(TEXT); b.setTextSize(16); b.setAllCaps(false);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color));
        b.setOnClickListener(v -> action.run());
        return b;
    }
    private void add(LinearLayout root, View v, int height) {
        root.addView(v, new LinearLayout.LayoutParams(-1, dp(height)));
    }
    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout root = column();
        root.setPadding(dp(16), dp(12), dp(16), dp(20));
        root.setBackgroundColor(BG);
        scroll.addView(root);
        setContentView(scroll);

        TextView title = label("Калькулятор", 23);
        title.setTextColor(0xffd5b8ff); title.setGravity(Gravity.CENTER);
        add(root, title, 46);
        display = label("0", 40);
        display.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        display.setPadding(dp(8), 0, dp(8), 0);
        add(root, display, 82);

        String[][] keys = {
            {"C", "⌫", "(", ")"},
            {"7", "8", "9", "÷"},
            {"4", "5", "6", "×"},
            {"1", "2", "3", "−"},
            {"0", ".", "%", "+"}
        };
        for (int r = 0; r < keys.length; r++) {
            GridLayout grid = new GridLayout(this);
            grid.setColumnCount(4);
            LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-1, dp(54));
            gp.bottomMargin = dp(6);
            root.addView(grid, gp);
            for (int c = 0; c < 4; c++) {
                final String k = keys[r][c];
                Button b = button(k, k.equals("=") ? PURPLE : PANEL, () -> tap(k));
                GridLayout.LayoutParams p = new GridLayout.LayoutParams();
                p.width = 0; p.height = -1; p.columnSpec = GridLayout.spec(c, 1, 1f);
                p.setMargins(dp(3), dp(2), dp(3), dp(2));
                grid.addView(b, p);
            }
        }

        Button equals = button("=", PURPLE, () -> tap("="));
        add(root, equals, 54);

        aiPanel = column();
        aiPanel.setVisibility(View.GONE);
        aiPanel.setPadding(0, dp(12), 0, 0);
        TextView aiTitle = label("✨  ИИ-ПОМОЩНИК", 20);
        aiTitle.setTextColor(0xffd5b8ff); aiTitle.setGravity(Gravity.CENTER);
        add(aiPanel, aiTitle, 44);
        add(aiPanel, label("Gemini — решение задач по тексту и фото", 14), 30);
        geminiKey = field("Gemini API key (вводится только в приложении)", true);
        add(aiPanel, geminiKey, 52);
        add(aiPanel, label("GPT — объяснения текстом (опционально)", 14), 30);
        openaiKey = field("OpenAI API key", true);
        add(aiPanel, openaiKey, 52);
        prompt = field("Напиши задачу или вопрос…", false);
        prompt.setSingleLine(false);
        prompt.setGravity(Gravity.TOP | Gravity.START);
        add(aiPanel, prompt, 96);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button photo = button("📷  Выбрать фото", PANEL, this::pickImage);
        Button gemini = button("Решить Gemini", PURPLE, () -> askGemini());
        actions.addView(photo, new LinearLayout.LayoutParams(0, dp(52), 1));
        actions.addView(gemini, new LinearLayout.LayoutParams(0, dp(52), 1));
        aiPanel.addView(actions);
        Button gpt = button("Объяснить через GPT", 0xff5b347e, () -> askOpenAI());
        add(aiPanel, gpt, 52);
        photoLabel = label("Фото не выбрано", 13);
        photoLabel.setTextColor(0xffb7a9c7);
        add(aiPanel, photoLabel, 30);
        answer = label("Привет! Я помогу решить задачу по фото или тексту.", 15);
        answer.setGravity(Gravity.TOP | Gravity.START);
        answer.setPadding(dp(12), dp(12), dp(12), dp(12));
        answer.setBackgroundColor(PANEL);
        add(aiPanel, answer, 220);
        TextView note = label("Режим ИИ открывается секретной комбинацией 14 + 88 =. Ключи не сохраняются.", 12);
        note.setTextColor(0xffa99bbd);
        add(aiPanel, note, 44);
        root.addView(aiPanel, new LinearLayout.LayoutParams(-1, -2));
    }

    private void tap(String key) {
        if (key.equals("C")) expression = "";
        else if (key.equals("⌫")) { if (!expression.isEmpty()) expression = expression.substring(0, expression.length()-1); }
        else if (key.equals("=")) {
            String secret = expression.replace(" ", "").replace("×", "*").replace("−", "-");
            if (secret.equals("14+88")) {
                aiPanel.setVisibility(View.VISIBLE);
                Toast.makeText(this, "ИИ-помощник разблокирован ✨", Toast.LENGTH_SHORT).show();
            }
            try { expression = format(new Parser(expression).parse()); }
            catch (Exception ex) { expression = "Ошибка"; }
        } else {
            if (expression.equals("Ошибка")) expression = "";
            expression += key;
        }
        display.setText(expression.isEmpty() ? "0" : expression);
    }
    private String format(double x) {
        if (!Double.isFinite(x)) throw new ArithmeticException();
        if (Math.abs(x) > 1e15) return String.format(java.util.Locale.US, "%.6g", x);
        if (x == Math.rint(x)) return Long.toString((long)x);
        return java.math.BigDecimal.valueOf(x).stripTrailingZeros().toPlainString();
    }

    private static class Parser {
        private final String s; private int i = 0;
        Parser(String s) { this.s = s.replace("×","*").replace("÷","/").replace("−","-").replace(" ",""); }
        double parse() { double v = sum(); if (i != s.length()) throw new IllegalArgumentException(); return v; }
        double sum() { double v = product(); while (i<s.length()) { char c=s.charAt(i); if(c=='+'){i++;v+=product();}else if(c=='-'){i++;v-=product();}else break;} return v; }
        double product() { double v=power(); while(i<s.length()){char c=s.charAt(i);if(c=='*'){i++;v*=power();}else if(c=='/'){i++;v/=power();}else break;}return v; }
        double power() { double v=unary(); if(i<s.length()&&s.charAt(i)=='^'){i++;v=Math.pow(v,power());} return v; }
        double unary() { if(i<s.length()&&s.charAt(i)=='+'){i++;return unary();} if(i<s.length()&&s.charAt(i)=='-'){i++;return -unary();} double v=atom(); if(i<s.length()&&s.charAt(i)=='%'){i++;v/=100.0;} return v; }
        double atom() {
            if(i>=s.length()) throw new IllegalArgumentException();
            if(s.charAt(i)=='('){i++;double v=sum();if(i>=s.length()||s.charAt(i)!=')')throw new IllegalArgumentException();i++;return v;}
            int start=i; boolean dot=false;
            while(i<s.length()){char c=s.charAt(i);if(c>='0'&&c<='9')i++;else if(c=='.'&&!dot){dot=true;i++;}else break;}
            if(start==i)throw new IllegalArgumentException();
            return Double.parseDouble(s.substring(start,i));
        }
    }

    private void pickImage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("image/*");
        startActivityForResult(Intent.createChooser(intent, "Выбери фото задачи"), PICK_IMAGE);
    }
    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if(requestCode==PICK_IMAGE && resultCode==RESULT_OK && data!=null) {
            selectedImage=data.getData();
            photoLabel.setText("Фото задачи выбрано");
        }
    }
    private void askGemini() {
        String key=geminiKey.getText().toString().trim();
        if(key.isEmpty()){toast("Введи Gemini API key");return;}
        String q=prompt.getText().toString().trim();
        if(q.isEmpty())q="Реши задачу на фото, если оно приложено. Объясни решение по шагам и проверь ответ.";
        final String query = q;
        final Uri image=selectedImage;
        answer.setText("Gemini решает…");
        worker.execute(() -> {
            try {
                JSONObject body=new JSONObject();
                JSONArray parts=new JSONArray();
                if(image!=null) {
                    byte[] bytes=readImage(image);
                    JSONObject inline=new JSONObject().put("mime_type","image/jpeg").put("data",Base64.encodeToString(bytes,Base64.NO_WRAP));
                    parts.put(new JSONObject().put("inline_data",inline));
                }
                parts.put(new JSONObject().put("text",query));
                body.put("contents",new JSONArray().put(new JSONObject().put("parts",parts)));
                String raw=post("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent",body.toString(),"x-goog-api-key",key);
                JSONObject response=new JSONObject(raw);
                JSONArray answerParts=response.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts");
                StringBuilder out=new StringBuilder();
                for(int n=0;n<answerParts.length();n++){String t=answerParts.getJSONObject(n).optString("text","");if(!t.isEmpty()){if(out.length()>0)out.append("\n");out.append(t);}}
                showAnswer(out.length()==0?"Gemini не вернул текст.":out.toString());
            } catch(Exception e){showAnswer("Ошибка Gemini: "+e.getMessage());}
        });
    }
    private void askOpenAI() {
        String key=openaiKey.getText().toString().trim();
        if(key.isEmpty()){toast("Для GPT нужен OpenAI API key. Подписка ChatGPT не включает API автоматически.");return;}
        String q=prompt.getText().toString().trim();
        if(q.isEmpty()){toast("Напиши вопрос для GPT");return;}
        answer.setText("GPT объясняет…");
        worker.execute(() -> {
            try {
                JSONObject textPart=new JSONObject().put("type","input_text").put("text",q);
                JSONArray content=new JSONArray().put(textPart);
                JSONObject inputItem=new JSONObject().put("role","user").put("content",content);
                JSONObject body=new JSONObject().put("model","gpt-4.1-mini").put("input",new JSONArray().put(inputItem));
                String raw=post("https://api.openai.com/v1/responses",body.toString(),"Authorization","Bearer "+key);
                JSONObject response=new JSONObject(raw);
                JSONArray output=response.optJSONArray("output"); StringBuilder out=new StringBuilder();
                if(output!=null)for(int a=0;a<output.length();a++){JSONArray parts=output.getJSONObject(a).optJSONArray("content");if(parts!=null)for(int b=0;b<parts.length();b++){String t=parts.getJSONObject(b).optString("text","");if(!t.isEmpty()){if(out.length()>0)out.append("\n");out.append(t);}}}
                showAnswer(out.length()==0?"GPT не вернул текст.":out.toString());
            }catch(Exception e){showAnswer("Ошибка GPT: "+e.getMessage());}
        });
    }
    private byte[] readImage(Uri uri) throws Exception {
        try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new Exception("Не удалось открыть фото");Bitmap bitmap=BitmapFactory.decodeStream(in);if(bitmap==null)throw new Exception("Формат фото не поддерживается");int max=1600; if(bitmap.getWidth()>max||bitmap.getHeight()>max){float scale=Math.min((float)max/bitmap.getWidth(),(float)max/bitmap.getHeight());bitmap=Bitmap.createScaledBitmap(bitmap,Math.round(bitmap.getWidth()*scale),Math.round(bitmap.getHeight()*scale),true);}ByteArrayOutputStream out=new ByteArrayOutputStream();bitmap.compress(Bitmap.CompressFormat.JPEG,82,out);return out.toByteArray();}
    }
    private String post(String address,String payload,String header,String value)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(address).openConnection();c.setRequestMethod("POST");c.setConnectTimeout(20000);c.setReadTimeout(90000);c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");c.setRequestProperty(header,value);
        byte[] bytes=payload.getBytes(StandardCharsets.UTF_8);try(OutputStream out=c.getOutputStream()){out.write(bytes);}
        int code=c.getResponseCode();InputStream stream=code>=200&&code<300?c.getInputStream():c.getErrorStream();ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[4096];int n;while((n=stream.read(buf))!=-1)out.write(buf,0,n);String response=new String(out.toByteArray(),StandardCharsets.UTF_8);c.disconnect();if(code<200||code>=300)throw new Exception("HTTP "+code+" "+response.substring(0,Math.min(500,response.length())));return response;
    }
    private void showAnswer(String text){runOnUiThread(()->answer.setText(text));}
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
    @Override protected void onDestroy(){worker.shutdownNow();super.onDestroy();}
}
