package com.n8299903droid.calculator;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.content.Intent;
import android.content.ClipData;
import android.os.Build;
import android.provider.MediaStore;
import android.net.Uri;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;
import android.graphics.Color;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewParent;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int PICK_IMAGE = 41;
    private static final int NOTIFICATION_PERMISSION_REQUEST = 73;
    private static final String NOTIFICATION_CHANNEL_ID = "calculator_ai_answers_v2";
    private static final int BG = Color.rgb(15, 11, 25);
    private static final int PANEL = Color.rgb(30, 22, 46);
    private static final int PURPLE = Color.rgb(130, 67, 220);
    private static final int TEXT = Color.WHITE;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private TextView display, photoLabel, answer;
    private ScrollView answerScroll;
    private boolean touchStartedOnAnswer = false;
    private LinearLayout aiPanel;
    private EditText aiKey, prompt;
    private String expression = "";
    private final ArrayList<Uri> selectedImages = new ArrayList<>();
    private SharedPreferences settings;
    private boolean solveWithSteps = true;
    private Button solveModeButton, answerModeButton;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(0);
        settings = getSharedPreferences("calculator_private_settings", MODE_PRIVATE);
        buildUi();
        createAnswerNotificationChannel();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, NOTIFICATION_PERMISSION_REQUEST);
        }
        handleNotificationIntent(getIntent());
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
        ScrollView scroll = new ScrollView(this) {
            @Override public boolean onInterceptTouchEvent(MotionEvent event) {
                if (aiPanel != null && aiPanel.getVisibility() == View.VISIBLE && answerScroll != null) {
                    if (event.getAction() == MotionEvent.ACTION_DOWN) {
                        int[] location = new int[2];
                        answerScroll.getLocationOnScreen(location);
                        float x = event.getRawX(), y = event.getRawY();
                        touchStartedOnAnswer = x >= location[0] && x <= location[0] + answerScroll.getWidth()
                                && y >= location[1] && y <= location[1] + answerScroll.getHeight();
                    }
                    if (touchStartedOnAnswer) {
                        if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL)
                            touchStartedOnAnswer = false;
                        return false;
                    }
                }
                return super.onInterceptTouchEvent(event);
            }
        };
        scroll.setFillViewport(true);
        LinearLayout root = column();
        root.setPadding(dp(16), dp(12), dp(16), dp(20));
        root.setBackgroundColor(BG);
        scroll.addView(root);
        setContentView(scroll);

        LinearLayout appHeader = new LinearLayout(this);
        appHeader.setGravity(Gravity.CENTER);
        TextView appAvatar = label("✦", 27);
        appAvatar.setGravity(Gravity.CENTER);
        appAvatar.setTextColor(Color.WHITE);
        GradientDrawable avatarBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xffb56cff, 0xff5922a8, 0xff24113e});
        avatarBg.setShape(GradientDrawable.OVAL);
        avatarBg.setStroke(dp(2), 0xffd7aaff);
        appAvatar.setBackground(avatarBg);
        appHeader.addView(appAvatar, new LinearLayout.LayoutParams(dp(42), dp(42)));
        TextView title = label("  Калькулятор", 23);
        title.setTextColor(0xffd5b8ff);
        appHeader.addView(title);
        add(root, appHeader, 52);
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
        LinearLayout aiHeader = new LinearLayout(this);
        aiHeader.setGravity(Gravity.CENTER);
        TextView aiAvatar = label("✧", 30);
        aiAvatar.setGravity(Gravity.CENTER);
        aiAvatar.setTextColor(Color.WHITE);
        GradientDrawable aiAvatarBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xffd39bff, 0xff8738df, 0xff35105f});
        aiAvatarBg.setShape(GradientDrawable.OVAL);
        aiAvatarBg.setStroke(dp(2), 0xffe6caff);
        aiAvatar.setBackground(aiAvatarBg);
        aiHeader.addView(aiAvatar, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView aiTitle = label("  VIOLET AI", 20);
        aiTitle.setTextColor(0xffd5b8ff);
        aiHeader.addView(aiTitle);
        add(aiPanel, aiHeader, 56);
        add(aiPanel, label("DeepSeek V4.1 Flash — вопросы и анализ фото", 14), 30);
        aiKey = field("DeepSeek API key", true);
        aiKey.setText(settings.getString("deepseek_api_key", ""));
        aiKey.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                settings.edit().putString("deepseek_api_key", s.toString()).apply();
            }
            @Override public void afterTextChanged(Editable e) {}
        });
        add(aiPanel, aiKey, 52);
        prompt = field("Напиши задачу или вопрос…", false);
        prompt.setSingleLine(false);
        prompt.setGravity(Gravity.TOP | Gravity.START);
        add(aiPanel, prompt, 96);

        add(aiPanel, label("Как отвечать?", 14), 30);
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        solveModeButton = button("С решением", PURPLE, () -> setAnswerMode(true));
        answerModeButton = button("Только ответ", PANEL, () -> setAnswerMode(false));
        modeRow.addView(solveModeButton, new LinearLayout.LayoutParams(0, dp(48), 1));
        modeRow.addView(answerModeButton, new LinearLayout.LayoutParams(0, dp(48), 1));
        aiPanel.addView(modeRow);
        setAnswerMode(true);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button photo = button("📷  Выбрать фото (до 10)", PANEL, this::pickImage);
        Button ask = button("Спросить ИИ", PURPLE, () -> askAI());
        actions.addView(photo, new LinearLayout.LayoutParams(0, dp(52), 1));
        actions.addView(ask, new LinearLayout.LayoutParams(0, dp(52), 1));
        aiPanel.addView(actions);
        photoLabel = label("Фото не выбраны · 0/10", 13);
        photoLabel.setTextColor(0xffb7a9c7);
        add(aiPanel, photoLabel, 30);
        answer = label("Привет! Я помогу решить задачу по фото или тексту.", 15);
        answer.setGravity(Gravity.TOP | Gravity.START);
        answer.setPadding(dp(12), dp(12), dp(12), dp(12));
        answer.setBackgroundColor(PANEL);
        answer.setTextIsSelectable(false);
        answer.setSingleLine(false);
        answer.setHorizontallyScrolling(false);
        answerScroll = new ScrollView(this);
        answerScroll.setFillViewport(false);
        answerScroll.setNestedScrollingEnabled(false);
        answerScroll.setVerticalScrollBarEnabled(true);
        answerScroll.setBackgroundColor(PANEL);
        answerScroll.addView(answer, new ScrollView.LayoutParams(-1, -2));
        answerScroll.setOnTouchListener((v, event) -> {
            ViewParent parent = v.getParent();
            if (parent != null) {
                if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL)
                    parent.requestDisallowInterceptTouchEvent(false);
                else
                    parent.requestDisallowInterceptTouchEvent(true);
            }
            return false;
        });
        add(aiPanel, answerScroll, 420);
        TextView note = label("Режим ИИ: 7 + 7 + 7 =. Ключ сохраняется на устройстве между запусками.", 12);
        note.setTextColor(0xffa99bbd);
        add(aiPanel, note, 44);
        root.addView(aiPanel, new LinearLayout.LayoutParams(-1, -2));
    }

    private void setAnswerMode(boolean withSteps) {
        solveWithSteps = withSteps;
        if (solveModeButton != null) solveModeButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(withSteps ? PURPLE : PANEL));
        if (answerModeButton != null) answerModeButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(withSteps ? PANEL : PURPLE));
    }

    private void tap(String key) {
        if (key.equals("C")) {
            expression = "";
            if (aiPanel.getVisibility() == View.VISIBLE) {
                aiPanel.setVisibility(View.GONE);
                prompt.setText("");
                selectedImages.clear();
                updatePhotoLabel();
                answer.setText("Привет! Я помогу решить задачу по фото или тексту.");
                Toast.makeText(this, "Обычный калькулятор", Toast.LENGTH_SHORT).show();
            }
        }
        else if (key.equals("⌫")) { if (!expression.isEmpty()) expression = expression.substring(0, expression.length()-1); }
        else if (key.equals("=")) {
            String secret = expression.replace(" ", "").replace("×", "*").replace("−", "-");
            if (secret.equals("7+7+7")) {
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
        Intent intent;
        if (Build.VERSION.SDK_INT >= 33) {
            intent = new Intent(MediaStore.ACTION_PICK_IMAGES);
            intent.setType("image/*");
            intent.putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, 10);
        } else {
            intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.setType("image/*");
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        }
        startActivityForResult(intent, PICK_IMAGE);
    }

    private void updatePhotoLabel() {
        int count = selectedImages.size();
        photoLabel.setText(count == 0 ? "Фото не выбраны · 0/10" : "Выбрано фото: " + count + "/10");
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_IMAGE && resultCode == RESULT_OK && data != null) {
            selectedImages.clear();
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount() && selectedImages.size() < 10; i++) {
                    Uri uri = clip.getItemAt(i).getUri();
                    if (uri != null) selectedImages.add(uri);
                }
            } else if (data.getData() != null) {
                selectedImages.add(data.getData());
            }
            updatePhotoLabel();
            if (!selectedImages.isEmpty()) Toast.makeText(this, "Выбрано фото: " + selectedImages.size(), Toast.LENGTH_SHORT).show();
        }
    }
    private void askAI() {
        String key=aiKey.getText().toString().trim();
        if(key.isEmpty()){toast("Вставь свой DeepSeek API-ключ");return;}
        String q=prompt.getText().toString().trim();
        if(q.isEmpty())q=selectedImages.isEmpty()?"Привет! Чем ты можешь помочь?":"Реши задачи на выбранных фото и объясни решение по шагам.";
        final String query=q;
        final boolean withSteps = solveWithSteps;
        final ArrayList<Uri> images=new ArrayList<>(selectedImages);
        answer.setText("ИИ думает…");
        worker.execute(() -> {
            try {
                JSONArray content=new JSONArray();
                content.put(new JSONObject().put("type","text").put("text",query));
                for (Uri image : images) {
                    byte[] bytes=readImage(image);
                    String dataUrl="data:image/jpeg;base64,"+Base64.encodeToString(bytes,Base64.NO_WRAP);
                    JSONObject imageUrl=new JSONObject().put("url",dataUrl);
                    content.put(new JSONObject().put("type","image_url").put("image_url",imageUrl));
                }
                String instruction = withSteps
                    ? "Ты помощник по математике и учебным задачам. Решай задачу полностью и подробно: укажи формулы, ход вычислений и объяснение каждого шага. В конце обязательно выдели итоговый ответ. Отвечай на русском, если пользователь не попросил другой язык."
                    : "Ты помощник по математике и учебным задачам. Дай только конечный ответ без решения, без промежуточных вычислений и без объяснений. Если по фото несколько задач, перечисли только ответы по порядку. Отвечай на русском, если пользователь не попросил другой язык.";
                JSONObject systemMessage=new JSONObject().put("role","system").put("content",instruction);
                JSONObject message=new JSONObject().put("role","user").put("content",content);
                JSONObject body=new JSONObject()
                    .put("model","deepseek-v4.1-flash-1017")
                    .put("messages",new JSONArray().put(systemMessage).put(message))
                    .put("max_tokens",withSteps ? 2048 : 512);
                String raw=post("https://api.aijuju.rest/v1/chat/completions",
                    body.toString(),"Authorization","Bearer "+key);
                JSONObject response=new JSONObject(raw);
                JSONArray choices=response.getJSONArray("choices");
                String result=choices.getJSONObject(0).getJSONObject("message").optString("content","");
                showAnswer(result.isEmpty()?"ИИ не вернул текстовый ответ.":result);
            } catch(Exception e) {
                showAnswer("Ошибка ИИ: "+e.getMessage());
            }
        });
    }
    private byte[] readImage(Uri uri) throws Exception {
        try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new Exception("Не удалось открыть фото");Bitmap bitmap=BitmapFactory.decodeStream(in);if(bitmap==null)throw new Exception("Формат фото не поддерживается");int max=1024; if(bitmap.getWidth()>max||bitmap.getHeight()>max){float scale=Math.min((float)max/bitmap.getWidth(),(float)max/bitmap.getHeight());bitmap=Bitmap.createScaledBitmap(bitmap,Math.round(bitmap.getWidth()*scale),Math.round(bitmap.getHeight()*scale),true);}ByteArrayOutputStream out=new ByteArrayOutputStream();bitmap.compress(Bitmap.CompressFormat.JPEG,82,out);return out.toByteArray();}
    }
    private String post(String address,String payload,String header,String value)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(address).openConnection();c.setRequestMethod("POST");c.setConnectTimeout(30000);c.setReadTimeout(180000);c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");c.setRequestProperty(header,value);
        byte[] bytes=payload.getBytes(StandardCharsets.UTF_8);try(OutputStream out=c.getOutputStream()){out.write(bytes);}
        int code=c.getResponseCode();InputStream stream=code>=200&&code<300?c.getInputStream():c.getErrorStream();ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[4096];int n;while((n=stream.read(buf))!=-1)out.write(buf,0,n);String response=new String(out.toByteArray(),StandardCharsets.UTF_8);c.disconnect();if(code<200||code>=300)throw new Exception("HTTP "+code+" "+response.substring(0,Math.min(500,response.length())));return response;
    }
    private void showAnswer(String text) {
        runOnUiThread(() -> {
            answer.setText(text);
            // Start at the beginning so the user can scroll through the entire answer.
            answerScroll.post(() -> answerScroll.scrollTo(0, 0));
            sendAnswerNotification(text);
        });
    }

    private void createAnswerNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                    NOTIFICATION_CHANNEL_ID, "Ответы ИИ", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Полные ответы ИИ из приложения Калькулятор");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private void sendAnswerNotification(String fullAnswer) {
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;

        int notificationId = (int) (System.currentTimeMillis() & 0x7fffffff);
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        openIntent.putExtra("open_ai_answer", true);
        openIntent.putExtra("notification_answer", fullAnswer);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, notificationId, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String preview = fullAnswer == null ? "" : fullAnswer;
        if (preview.length() > 180) preview = preview.substring(0, 180) + "…";

        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, NOTIFICATION_CHANNEL_ID)
                : new Notification.Builder(this);
        builder.setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Калькулятор ИИ")
                .setContentText(preview)
                .setStyle(new Notification.BigTextStyle().bigText(fullAnswer == null ? "" : fullAnswer))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setPriority(Notification.PRIORITY_HIGH)
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(false);

        if (Build.VERSION.SDK_INT < 33
                || checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED) {
            manager.notify(notificationId, builder.build());
        }
    }

    private void handleNotificationIntent(Intent intent) {
        if (intent == null || !intent.getBooleanExtra("open_ai_answer", false)) return;
        aiPanel.setVisibility(View.VISIBLE);
        String notificationAnswer = intent.getStringExtra("notification_answer");
        if (notificationAnswer != null) answer.setText(notificationAnswer);
        answerScroll.post(() -> answerScroll.fullScroll(View.FOCUS_UP));
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleNotificationIntent(intent);
    }
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
    @Override protected void onDestroy(){worker.shutdownNow();super.onDestroy();}
}
