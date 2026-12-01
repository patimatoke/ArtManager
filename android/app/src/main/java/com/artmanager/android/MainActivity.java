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
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
 private static final int BG=Color.rgb(18,16,19), CARD=Color.rgb(29,25,30), ACCENT=Color.rgb(72,43,54), TEXT=Color.rgb(216,207,210), MUTED=Color.rgb(129,116,123);
 private final ExecutorService executor=Executors.newSingleThreadExecutor();
 private SharedPreferences preferences;
 private String apiUrl, accessToken, userRole="CLIENT", userName="";
 private LinearLayout content;
 private TextView feedback;
 private boolean registrationMode;
 private JSONObject currentOrder;
 private long currentOrderId;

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
  userRole=p.optString("role","CLIENT"); userName=p.optString("displayName","Пользователь");
  buildPage("Мой профиль","Добро пожаловать в ArtManager");
  addInfo("Имя",userName); addInfo("Почта",p.optString("email","—"));
  addInfo("Роль","ARTIST".equals(userRole)?"Художник":"Клиент");
  String bio=p.optString("bio",""), contacts=p.optString("contactInfo","");
  addInfo("О себе",bio.trim().isEmpty()?"Пока ничего не указано":bio); addInfo("Контакты",contacts.trim().isEmpty()?"Не указаны":contacts); addInfo("Сервер",apiUrl);
  TextView note=message(); note.setText("Общий аккаунт: заказы синхронизируются через сервер ArtManager."); content.addView(note);
  Button orders=button("Мои заказы"); content.addView(orders); orders.setOnClickListener(v->loadOrders());
  Button logout=button("Выйти из аккаунта"); content.addView(logout); logout.setOnClickListener(v->{accessToken=null;showAuthScreen();});
 }

 private void loadOrders() {
  buildPage("Мои заказы","Твои проекты и их текущие статусы");
  feedback=message(); feedback.setText("Загружаем заказы…"); content.addView(feedback);
  Button refresh=button("Обновить список"); content.addView(refresh); refresh.setOnClickListener(v->loadOrders());
  executor.execute(()->{try{JSONArray items=Api.requestArray(apiUrl,"GET","/api/orders",null,accessToken);runOnUiThread(()->renderOrders(items));}
   catch(Exception ex){runOnUiThread(()->feedback.setText(friendlyError(ex)));}});
 }
 private void renderOrders(JSONArray items) {
  content.removeView(feedback);
  if(items.length()==0){TextView empty=message();empty.setText("Пока заказов нет. Когда появится новый проект, он будет здесь.");content.addView(empty);return;}
  for(int i=0;i<items.length();i++){
   JSONObject order=items.optJSONObject(i); if(order==null)continue;
   LinearLayout card=card();
   TextView title=label(order.optString("title","Без названия"),19,true);card.addView(title);
   card.addView(label("Заказ №"+order.optLong("id")+" · "+statusName(order.optString("status","")),13,false));
   card.addView(label(("ARTIST".equals(userRole)?"Клиент: ":"Художник: ")+( "ARTIST".equals(userRole)?order.optString("clientName","—"):order.optString("artistName","—")),14,false));
   String price=order.isNull("agreedPrice")?"Цена не указана":order.optString("agreedPrice")+" ₽";
   card.addView(label(price+"   ·   "+typeName(order.optString("orderType","")),14,false));
   String due=order.optString("dueDate","");if(!due.isEmpty())card.addView(label("Срок: "+due,13,false));
   Button open=button("Открыть заказ");card.addView(open);long id=order.optLong("id");open.setOnClickListener(v->loadOrder(id));
   content.addView(card,matchWrap());
  }
 }
 private void loadOrder(long id) {
  currentOrderId=id;buildPage("Заказ №"+id,"Подробности проекта");
  feedback=message();feedback.setText("Загружаем заказ…");content.addView(feedback);
  executor.execute(()->{try{JSONObject order=Api.request(apiUrl,"GET","/api/orders/"+id,null,accessToken);JSONArray messages=Api.requestArray(apiUrl,"GET","/api/orders/"+id+"/messages",null,accessToken);runOnUiThread(()->renderOrder(order,messages));}
   catch(Exception ex){runOnUiThread(()->feedback.setText(friendlyError(ex)));}});
 }
 private void renderOrder(JSONObject o,JSONArray messages) {
  currentOrder=o;content.removeView(feedback);
  addInfo("Название",o.optString("title","—"));addInfo("Статус",statusName(o.optString("status","")));
  addInfo("Тип работы",typeName(o.optString("orderType",""))+" · "+("DETAILED".equals(o.optString("backgroundType"))?"Детализированный фон":"Без фона"));
  addInfo("Описание",o.optString("description","—"));
  String character=o.optString("characterDetails","");if(!character.isEmpty())addInfo("Персонаж",character);
  addInfo("Клиент",o.optString("clientName","—"));addInfo("Художник",o.optString("artistName","—"));
  addInfo("Стоимость",o.isNull("agreedPrice")?"Не указана":o.optString("agreedPrice")+" ₽");
  String due=o.optString("dueDate","");addInfo("Срок",due.isEmpty()?"Пока не назначен":due);
  if("ARTIST".equals(userRole))renderStatusActions(o);
  Button chat=button("Перейти к переписке");content.addView(chat);chat.setOnClickListener(v->showChat(messages));
  Button back=button("← К списку заказов");content.addView(back);back.setOnClickListener(v->loadOrders());
 }
 private void renderStatusActions(JSONObject o) {
  String current=o.optString("status","NEW");
  String[] statuses={"ACCEPTED","IN_PROGRESS","WAITING_FOR_CLIENT","COMPLETED","CANCELLED"};
  String[] labels={"Принять заказ","Начать работу","Ожидает клиента","Завершить","Отменить"};
  TextView heading=label("Управление статусом",16,true);content.addView(heading);
  for(int i=0;i<statuses.length;i++){
   final String next=statuses[i];if(next.equals(current)||"COMPLETED".equals(current)||"CANCELLED".equals(current))continue;
   Button action=button(labels[i]);content.addView(action);action.setOnClickListener(v->{
    JSONObject body=new JSONObject();try{body.put("status",next);}catch(Exception ignored){}
    action.setEnabled(false);executor.execute(()->{try{Api.request(apiUrl,"PATCH","/api/orders/"+currentOrderId+"/status",body,accessToken);runOnUiThread(()->loadOrder(currentOrderId));}
     catch(Exception ex){runOnUiThread(()->{action.setEnabled(true);toast(friendlyError(ex));});}});
   });
  }
 }
 private void showChat(JSONArray messages) {
  buildPage("Переписка","Заказ №"+currentOrderId);
  LinearLayout transcript=card();content.addView(transcript,matchWrap());
  renderMessages(transcript,messages);
  EditText draft=field("Напиши сообщение…","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
  content.addView(draft);
  Spinner kind=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,new String[]{"Сообщение","Запрос на исправление"});
  a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);kind.setAdapter(a);kind.setBackgroundColor(CARD);
  if(!"CLIENT".equals(userRole)){kind.setVisibility(View.GONE);}content.addView(kind);
  Button send=button("Отправить");content.addView(send);
  send.setOnClickListener(v->{String text=draft.getText().toString().trim();if(text.isEmpty()){toast("Напиши текст сообщения.");return;}
   JSONObject body=new JSONObject();try{body.put("type","CLIENT".equals(userRole)&&kind.getSelectedItemPosition()==1?"REVISION_REQUEST":"COMMENT");body.put("body",text);}catch(Exception ignored){}
   send.setEnabled(false);executor.execute(()->{try{Api.request(apiUrl,"POST","/api/orders/"+currentOrderId+"/messages",body,accessToken);JSONArray updated=Api.requestArray(apiUrl,"GET","/api/orders/"+currentOrderId+"/messages",null,accessToken);runOnUiThread(()->showChat(updated));}
    catch(Exception ex){runOnUiThread(()->{send.setEnabled(true);toast(friendlyError(ex));});}});
  });
  Button back=button("← К заказу");content.addView(back);back.setOnClickListener(v->loadOrder(currentOrderId));
 }
 private void renderMessages(LinearLayout box,JSONArray messages) {
  if(messages.length()==0){box.addView(label("Сообщений пока нет. Начни разговор!",14,false));return;}
  for(int i=0;i<messages.length();i++){JSONObject m=messages.optJSONObject(i);if(m==null)continue;
   String author=m.optString("authorName","Участник");String type="REVISION_REQUEST".equals(m.optString("type"))?" · запрос на исправление":"";
   TextView bubble=label(author+type+"\n"+m.optString("body",""),14,false);
   bubble.setPadding(dp(12),dp(10),dp(12),dp(10));bubble.setBackgroundColor(BG);
   LinearLayout.LayoutParams lp=matchWrap();lp.bottomMargin=dp(8);box.addView(bubble,lp);
  }
 }
 private String statusName(String s){switch(s){case "NEW":return "Новый";case "ACCEPTED":return "Принят";case "IN_PROGRESS":return "В работе";case "WAITING_FOR_CLIENT":return "Ожидает ответа клиента";case "COMPLETED":return "Завершён";case "CANCELLED":return "Отменён";default:return s;}}
 private String typeName(String s){switch(s){case "SKETCH":return "Скетч";case "LINEART":return "Лайнарт";case "FULL_COLOR":return "Цветная работа";case "FULL_ILLUSTRATION":return "Полная иллюстрация";default:return s;}}
 private LinearLayout card(){LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(12),dp(12),dp(12),dp(12));box.setBackgroundColor(BG);return box;}
 private TextView label(String value,int size,boolean bold){TextView t=new TextView(this);t.setText(value);t.setTextColor(TEXT);t.setTextSize(size);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setPadding(dp(2),dp(5),dp(2),dp(5));return t;}
 private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
 private void buildPage(String title,String subtitle) {
  ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(BG);
  LinearLayout outer=new LinearLayout(this); outer.setOrientation(LinearLayout.VERTICAL); outer.setPadding(dp(22),dp(36),dp(22),dp(28)); outer.setGravity(Gravity.CENTER_HORIZONTAL); scroll.addView(outer);
  TextView h=new TextView(this); h.setText(title); h.setTextColor(TEXT); h.setTextSize(30); h.setTypeface(Typeface.DEFAULT,Typeface.BOLD); h.setGravity(Gravity.CENTER); outer.addView(h,matchWrap());
  TextView sub=new TextView(this); sub.setText(subtitle); sub.setTextColor(MUTED); sub.setTextSize(14); sub.setGravity(Gravity.CENTER);
  LinearLayout.LayoutParams sp=matchWrap(); sp.bottomMargin=dp(26); outer.addView(sub,sp);
  content=new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL); content.setPadding(dp(16),dp(18),dp(16),dp(18)); content.setBackgroundColor(CARD); outer.addView(content,matchWrap()); setContentView(scroll);
 }
 private EditText field(String hint,String value,int type) {
  EditText e=new EditText(this); e.setSingleLine(type!= (InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE)); e.setHint(hint); e.setText(value); e.setTextColor(TEXT); e.setHintTextColor(MUTED); e.setTextSize(15); e.setInputType(type); e.setPadding(dp(12),dp(10),dp(12),dp(10));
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
  static String read(java.net.HttpURLConnection c)throws Exception {
   int status=c.getResponseCode();java.io.InputStream stream=status>=200&&status<300?c.getInputStream():c.getErrorStream();String response="";
   if(stream!=null)try(java.io.InputStream in=stream;java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream()){byte[] buffer=new byte[4096];int count;while((count=in.read(buffer))!=-1)bytes.write(buffer,0,count);response=new String(bytes.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);}
   if(status<200||status>=300){String error=response;try{JSONObject j=new JSONObject(response);error=j.optString("error",j.optString("message","Ошибка сервера: HTTP "+status));}catch(Exception ignored){}throw new IOException(error.isEmpty()?"Ошибка сервера: HTTP "+status:error);}
   return response;
  }
  static java.net.HttpURLConnection open(String base,String method,String path,String token)throws Exception{
   java.net.HttpURLConnection c=(java.net.HttpURLConnection)new java.net.URL(base+path).openConnection();c.setRequestMethod(method);c.setConnectTimeout(15000);c.setReadTimeout(15000);c.setRequestProperty("Accept","application/json");
   if(token!=null&&!token.trim().isEmpty())c.setRequestProperty("Authorization","Bearer "+token);return c;
  }
  static JSONObject request(String base,String method,String path,JSONObject body,String token)throws Exception{
   java.net.HttpURLConnection c=null;try{c=open(base,method,path,token);if(body!=null){c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json; charset=utf-8");try(java.io.OutputStream o=c.getOutputStream()){o.write(body.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));}}
    String response=read(c);return response.trim().isEmpty()?new JSONObject():new JSONObject(response);
   }finally{if(c!=null)c.disconnect();}
  }
  static JSONArray requestArray(String base,String method,String path,JSONObject body,String token)throws Exception{
   java.net.HttpURLConnection c=null;try{c=open(base,method,path,token);if(body!=null){c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json; charset=utf-8");try(java.io.OutputStream o=c.getOutputStream()){o.write(body.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));}}
    String response=read(c);return new JSONArray(response);
   }finally{if(c!=null)c.disconnect();}
  }
 }
}
