package com.artmanager.android;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.JSONObject;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
 private static final int BG=Color.rgb(18,16,19), CARD=Color.rgb(29,25,30), ACCENT=Color.rgb(72,43,54), TEXT=Color.rgb(216,207,210), MUTED=Color.rgb(129,116,123);
 private final ExecutorService executor=Executors.newSingleThreadExecutor();
 private SharedPreferences preferences;
 private String apiUrl, accessToken;
 private LinearLayout content;
 private TextView feedback;
 private boolean registrationMode;

 @Override protected void onCreate(Bundle state) {
  super.onCreate(state); getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG);
  preferences=getSharedPreferences("artmanager_settings",MODE_PRIVATE);
  apiUrl=preferences.getString("api_url",BuildConfig.DEFAULT_API_URL); showAuthScreen();
 }

 private void showAuthScreen() {
  registrationMode=false; buildPage("ArtManager","Твоя творческая мастерская");
  EditText url=field("Адрес сервера",apiUrl,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
  EditText name=field("Как к тебе обращаться","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PERSON_NAME);
  EditText email=field("Электронная почта","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
  EditText password=field("Пароль (не менее 8 символов)","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
  Spinner role=new Spinner(this);
  ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,new String[]{"Клиент","Художник"});
  adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); role.setAdapter(adapter); role.setBackgroundColor(CARD);
  EditText invite=field("Код приглашения художника","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
  name.setVisibility(View.GONE); role.setVisibility(View.GONE); invite.setVisibility(View.GONE);
  Button submit=button("Войти"), toggle=button("Создать аккаунт"), health=button("Проверить подключение");
  content.addView(url); content.addView(email); content.addView(password); content.addView(name); content.addView(role); content.addView(invite);
  content.addView(submit); content.addView(toggle); content.addView(health); feedback=message(); content.addView(feedback);
  toggle.setOnClickListener(v->{
   registrationMode=!registrationMode; name.setVisibility(registrationMode?View.VISIBLE:View.GONE); role.setVisibility(registrationMode?View.VISIBLE:View.GONE);
   invite.setVisibility(registrationMode&&role.getSelectedItemPosition()==1?View.VISIBLE:View.GONE);
   submit.setText(registrationMode?"Зарегистрироваться":"Войти"); toggle.setText(registrationMode?"У меня уже есть аккаунт":"Создать аккаунт"); feedback.setText("");
  });
  role.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
   @Override public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id){invite.setVisibility(registrationMode&&pos==1?View.VISIBLE:View.GONE);}
   @Override public void onNothingSelected(android.widget.AdapterView<?> p){}
  });
  submit.setOnClickListener(v->{
   apiUrl=normalizeUrl(url.getText().toString());
   if(apiUrl.isEmpty()){feedback.setText("Укажи адрес сервера.");return;}
   preferences.edit().putString("api_url",apiUrl).apply();
   String mail=email.getText().toString().trim(), pass=password.getText().toString();
   if(mail.isEmpty()||pass.isEmpty()){feedback.setText("Заполни почту и пароль.");return;}
   JSONObject body=new JSONObject();
   try {
    body.put("email",mail); body.put("password",pass); String endpoint="/api/auth/login";
    if(registrationMode){
     String display=name.getText().toString().trim(); if(display.isEmpty()){feedback.setText("Укажи имя.");return;}
     body.put("displayName",display); body.put("role",role.getSelectedItemPosition()==1?"ARTIST":"CLIENT");
     if(role.getSelectedItemPosition()==1)body.put("artistRegistrationCode",invite.getText().toString());
     endpoint="/api/auth/register";
    }
    submit.setEnabled(false); feedback.setText("Подключаемся к ArtManager…"); final String path=endpoint;
    executor.execute(()->{
     try { JSONObject response=Api.request(apiUrl,"POST",path,body,null); accessToken=response.getString("token"); runOnUiThread(()->loadProfile(submit)); }
     catch(Exception ex){runOnUiThread(()->{submit.setEnabled(true);feedback.setText(friendlyError(ex));});}
    });
   } catch(Exception ex){feedback.setText("Не удалось подготовить запрос.");}
  });
  health.setOnClickListener(v->{
   apiUrl=normalizeUrl(url.getText().toString()); if(apiUrl.isEmpty()){feedback.setText("Укажи адрес сервера.");return;}
   preferences.edit().putString("api_url",apiUrl).apply(); feedback.setText("Проверяем сервер…");
   executor.execute(()->{try{JSONObject result=Api.request(apiUrl,"GET","/api/health",null,null);runOnUiThread(()->feedback.setText("Сервер доступен: "+result.optString("status","OK")));}
    catch(Exception ex){runOnUiThread(()->feedback.setText(friendlyError(ex)));}});
  });
 }

 private void loadProfile(Button submit) {
  feedback.setText("Загружаем профиль…");
  executor.execute(()->{try{JSONObject p=Api.request(apiUrl,"GET","/api/users/me",null,accessToken);runOnUiThread(()->showProfile(p));}
   catch(Exception ex){runOnUiThread(()->{submit.setEnabled(true);feedback.setText(friendlyError(ex));});}});
 }
 private void showProfile(JSONObject p) {
  buildPage("Мой профиль","Добро пожаловать в ArtManager");
  addInfo("Имя",p.optString("displayName","—")); addInfo("Почта",p.optString("email","—"));
  String role=p.optString("role","—"); addInfo("Роль","ARTIST".equals(role)?"Художник":"CLIENT".equals(role)?"Клиент":role);
  String bio=p.optString("bio",""), contacts=p.optString("contactInfo","");
  addInfo("О себе",bio.trim().isEmpty()?"Пока ничего не указано":bio); addInfo("Контакты",contacts.trim().isEmpty()?"Не указаны":contacts); addInfo("Сервер",apiUrl);
  TextView note=message(); note.setText("Ты подключена к общему серверу ArtManager. При входе в этот аккаунт на другом устройстве будут доступны те же данные."); content.addView(note);
  Button logout=button("Выйти из аккаунта"); content.addView(logout); logout.setOnClickListener(v->{accessToken=null;showAuthScreen();});
 }
 private void buildPage(String title,String subtitle) {
  ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(BG);
  LinearLayout outer=new LinearLayout(this); outer.setOrientation(LinearLayout.VERTICAL); outer.setPadding(dp(22),dp(36),dp(22),dp(28)); outer.setGravity(Gravity.CENTER_HORIZONTAL); scroll.addView(outer);
  TextView h=new TextView(this); h.setText(title); h.setTextColor(TEXT); h.setTextSize(30); h.setTypeface(Typeface.DEFAULT,Typeface.BOLD); h.setGravity(Gravity.CENTER); outer.addView(h,matchWrap());
  TextView sub=new TextView(this); sub.setText(subtitle); sub.setTextColor(MUTED); sub.setTextSize(14); sub.setGravity(Gravity.CENTER);
  LinearLayout.LayoutParams sp=matchWrap(); sp.bottomMargin=dp(26); outer.addView(sub,sp);
  content=new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL); content.setPadding(dp(16),dp(18),dp(16),dp(18)); content.setBackgroundColor(CARD); outer.addView(content,matchWrap()); setContentView(scroll);
 }
 private EditText field(String hint,String value,int type) {
  EditText e=new EditText(this); e.setSingleLine(true); e.setHint(hint); e.setText(value); e.setTextColor(TEXT); e.setHintTextColor(MUTED); e.setTextSize(15); e.setInputType(type); e.setPadding(dp(12),dp(10),dp(12),dp(10));
  e.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ACCENT)); LinearLayout.LayoutParams p=matchWrap();p.bottomMargin=dp(12);e.setLayoutParams(p);return e;
 }
 private Button button(String label) {
  Button b=new Button(this);b.setText(label);b.setTextColor(TEXT);b.setAllCaps(false);b.setTextSize(14);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ACCENT));
  LinearLayout.LayoutParams p=matchWrap();p.topMargin=dp(8);b.setLayoutParams(p);return b;
 }
 private TextView message(){TextView t=new TextView(this);t.setTextColor(MUTED);t.setTextSize(13);t.setPadding(dp(4),dp(14),dp(4),dp(4));return t;}
 private void addInfo(String label,String value){TextView t=new TextView(this);t.setText(label+"\n"+value);t.setTextColor(TEXT);t.setTextSize(15);t.setPadding(dp(12),dp(12),dp(12),dp(12));t.setBackgroundColor(BG);LinearLayout.LayoutParams p=matchWrap();p.bottomMargin=dp(8);content.addView(t,p);}
 private LinearLayout.LayoutParams matchWrap(){return new LinearLayout.LayoutParams(-1,-2);}
 private int dp(int v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
 private String normalizeUrl(String s){String r=s==null?"":s.trim();while(r.endsWith("/"))r=r.substring(0,r.length()-1);return r;}
 private String friendlyError(Exception ex){String e=ex.getMessage()==null?"Не удалось подключиться к серверу.":ex.getMessage();if(e.contains("Failed to connect")||e.contains("Unable to resolve host")||e.contains("CLEARTEXT"))return "Нет соединения. Проверь адрес сервера и подключение к интернету.";return e;}
 @Override protected void onDestroy(){super.onDestroy();executor.shutdownNow();}

 private static final class Api {
  static JSONObject request(String base,String method,String path,JSONObject body,String token)throws Exception{
   java.net.HttpURLConnection c=null;
   try{
    c=(java.net.HttpURLConnection)new java.net.URL(base+path).openConnection();c.setRequestMethod(method);c.setConnectTimeout(15000);c.setReadTimeout(15000);c.setRequestProperty("Accept","application/json");
    if(token!=null&&!token.trim().isEmpty())c.setRequestProperty("Authorization","Bearer "+token);
    if(body!=null){c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json; charset=utf-8");try(java.io.OutputStream o=c.getOutputStream()){o.write(body.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));}}
    int status=c.getResponseCode();java.io.InputStream stream=status>=200&&status<300?c.getInputStream():c.getErrorStream();String response="";
    if(stream!=null)try(java.io.InputStream in=stream;java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream()){byte[] buffer=new byte[4096]; int count; while((count=in.read(buffer))!=-1){bytes.write(buffer,0,count);} response=new String(bytes.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);}
    JSONObject json=response.trim().isEmpty()?new JSONObject():new JSONObject(response);
    if(status<200||status>=300)throw new IOException(json.optString("error",json.optString("message","Ошибка сервера: HTTP "+status)));
    return json;
   }finally{if(c!=null)c.disconnect();}
  }
 }
}
