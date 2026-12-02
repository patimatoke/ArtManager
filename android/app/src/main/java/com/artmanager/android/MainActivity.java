package com.artmanager.android;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.Intent;
import android.net.Uri;
import android.graphics.BitmapFactory;
import android.app.AlertDialog;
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
 private long currentUserId;
 private LinearLayout content;
 private TextView feedback;
 private boolean registrationMode;
 private JSONObject currentOrder;
 private long currentOrderId;
 private String pendingGalleryTitle="", pendingGalleryDescription="", pendingGalleryCategory="Другое";
 private final java.util.Map<Long,android.graphics.Bitmap> galleryThumbnailCache=new java.util.concurrent.ConcurrentHashMap<>();
 private final java.util.Set<Long> galleryThumbnailLoading=java.util.concurrent.ConcurrentHashMap.newKeySet();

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
  userRole=p.optString("role","CLIENT"); userName=p.optString("displayName","Пользователь"); currentUserId=p.optLong("id",0);
  buildPage("Мой профиль","Добро пожаловать в ArtManager");
  if(p.optBoolean("avatarAvailable",false)){Button avatar=button("Посмотреть аватар");content.addView(avatar);avatar.setOnClickListener(v->previewOwnImage("/api/users/me/avatar","Мой аватар"));}
  addInfo("Имя",userName); addInfo("Почта",p.optString("email","—"));
  addInfo("Роль","ARTIST".equals(userRole)?"Художник":"Клиент");
  String bio=p.optString("bio",""), contacts=p.optString("contactInfo","");
  addInfo("О себе",bio.trim().isEmpty()?"Пока ничего не указано":bio); addInfo("Контакты",contacts.trim().isEmpty()?"Не указаны":contacts);
  if("ARTIST".equals(userRole)){
   String tagline=p.optString("tagline","");String specialization=p.optString("specialization","");
   addInfo("Краткое описание",tagline.isEmpty()?"Не указано":tagline);addInfo("Специализация",specialization.isEmpty()?"Не указана":specialization);
   addInfo("Цвет оформления",p.optString("accentColor","#482b36"));
   if(p.optBoolean("coverAvailable",false)){Button cover=button("Посмотреть обложку");content.addView(cover);cover.setOnClickListener(v->previewOwnImage("/api/users/me/cover","Обложка профиля"));}
  }
  addInfo("Сервер",apiUrl);
  TextView note=message(); note.setText("Общий аккаунт: заказы синхронизируются через сервер ArtManager."); content.addView(note);
  Button edit=button("✎ Редактировать профиль");content.addView(edit);edit.setOnClickListener(v->showProfileEditor(p));
  if("ARTIST".equals(userRole)){Button priceManager=button("₽ Мой прайс-лист");content.addView(priceManager);priceManager.setOnClickListener(v->loadPriceManager());Button promoManager=button("% Мои промокоды");content.addView(promoManager);promoManager.setOnClickListener(v->loadPromoCodes());Button regular=button("♡ Постоянные клиенты");content.addView(regular);regular.setOnClickListener(v->loadRegularClients());}
  Button orders=button("Мои заказы"); content.addView(orders); orders.setOnClickListener(v->loadOrders());
  Button gallery=button("Галерея работ"); content.addView(gallery); gallery.setOnClickListener(v->loadGallery());
  if("CLIENT".equals(userRole)){Button create=button("＋ Создать заказ");content.addView(create);create.setOnClickListener(v->showCreateOrder());Button artists=button("Найти художника");content.addView(artists);artists.setOnClickListener(v->loadArtists());}
  Button logout=button("Выйти из аккаунта"); content.addView(logout); logout.setOnClickListener(v->{accessToken=null;showAuthScreen();});
 }
 private void showProfileEditor(JSONObject p){
  buildPage("Редактирование профиля","Обнови информацию, которую увидят другие пользователи");
  EditText display=field("Имя и отображаемое имя",p.optString("displayName",""),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
  EditText bio=field("О себе",p.optString("bio",""),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
  EditText contacts=field("Контакты (ссылки, Telegram и т. п.)",p.optString("contactInfo",""),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
  content.addView(label("Основная информация",16,true));content.addView(display);content.addView(bio);content.addView(contacts);
  Spinner colors=null;EditText tagline=null;EditText specialization=null;
  if("ARTIST".equals(userRole)){
   tagline=field("Короткая фраза о твоём творчестве",p.optString("tagline",""),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
   specialization=field("Специализация",p.optString("specialization",""),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
   content.addView(label("Страница художника",16,true));content.addView(tagline);content.addView(specialization);
   content.addView(label("Приглушённый цвет акцента",14,true));colors=spinner();
   String[] names={"Бордовый · #482b36","Тёмный винный · #35212a","Графитовый сливовый · #3b3038","Пыльный сливовый · #40343c","Тёплый бордо · #51404a","Серо-сливовый · #5a4650"};
   String[] values={"#482b36","#35212a","#3b3038","#40343c","#51404a","#5a4650"};setSpinner(colors,names);String current=p.optString("accentColor","#482b36");for(int i=0;i<values.length;i++)if(values[i].equalsIgnoreCase(current))colors.setSelection(i);content.addView(colors);
  }
  final EditText taglineInput=tagline, specializationInput=specialization;final Spinner colorSpinner=colors;
  Button save=button("Сохранить изменения");content.addView(save);
  Button avatar=button(p.optBoolean("avatarAvailable",false)?"Изменить аватар":"Загрузить аватар");content.addView(avatar);avatar.setOnClickListener(v->pickProfileImage(4104));
  if(p.optBoolean("avatarAvailable",false)){Button remove=button("Удалить аватар");content.addView(remove);remove.setOnClickListener(v->confirmDeleteProfileImage("/api/users/me/avatar","Удалить аватар?"));}
  if("ARTIST".equals(userRole)){
   Button cover=button(p.optBoolean("coverAvailable",false)?"Изменить обложку":"Загрузить обложку");content.addView(cover);cover.setOnClickListener(v->pickProfileImage(4105));
   if(p.optBoolean("coverAvailable",false)){Button removeCover=button("Удалить обложку");content.addView(removeCover);removeCover.setOnClickListener(v->confirmDeleteProfileImage("/api/users/me/cover","Удалить обложку?"));}
  }
  TextView hint=message();hint.setText("Аватар: JPEG, PNG или WebP до 5 МБ. Обложка: до 8 МБ.");content.addView(hint);
  save.setOnClickListener(v->{
   String name=display.getText().toString().trim(),about=bio.getText().toString().trim(),contact=contacts.getText().toString().trim();
   if(name.isEmpty()||name.length()>80||about.length()>1000||contact.length()>200){toast("Проверь имя (до 80 символов), описание (до 1000) и контакты (до 200).");return;}
   JSONObject profile=new JSONObject();try{profile.put("displayName",name);profile.put("bio",about);profile.put("contactInfo",contact);}catch(Exception ex){toast("Не удалось подготовить профиль.");return;}
   JSONObject branding=null;if("ARTIST".equals(userRole)){branding=new JSONObject();try{branding.put("tagline",taglineInput.getText().toString().trim());branding.put("specialization",specializationInput.getText().toString().trim());String selected=colorSpinner.getSelectedItem().toString();branding.put("accentColor",selected.substring(selected.indexOf("#")));}catch(Exception ex){toast("Не удалось подготовить оформление.");return;}}
   JSONObject finalBranding=branding;save.setEnabled(false);hint.setText("Сохраняем профиль…");
   executor.execute(()->{try{Api.request(apiUrl,"PATCH","/api/users/me/profile",profile,accessToken);JSONObject updated=finalBranding==null?Api.request(apiUrl,"GET","/api/users/me",null,accessToken):Api.request(apiUrl,"PATCH","/api/users/me/artist-branding",finalBranding,accessToken);runOnUiThread(()->{toast("Профиль обновлён!");showProfile(updated);});}
    catch(Exception ex){runOnUiThread(()->{save.setEnabled(true);hint.setText(friendlyError(ex));});}});
  });
  Button back=button("← Назад в профиль");content.addView(back);back.setOnClickListener(v->showProfile(p));
 }
 private void pickProfileImage(int requestCode){
  Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("image/*");startActivityForResult(intent,requestCode);
 }
 private void previewOwnImage(String path,String title){
  executor.execute(()->{try{byte[] bytes=Api.download(apiUrl,path,accessToken);android.graphics.Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length);runOnUiThread(()->{if(bitmap==null){toast("Не удалось открыть изображение.");return;}ImageView image=new ImageView(this);image.setImageBitmap(bitmap);image.setAdjustViewBounds(true);image.setMaxHeight(dp(560));image.setScaleType(ImageView.ScaleType.FIT_CENTER);new AlertDialog.Builder(this).setTitle(title).setView(image).setPositiveButton("Закрыть",null).show();});}catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}});
 }
 private void confirmDeleteProfileImage(String path,String title){
  new AlertDialog.Builder(this).setTitle(title).setMessage("Изображение будет удалено из профиля.").setNegativeButton("Отмена",null).setPositiveButton("Удалить",(d,w)->executor.execute(()->{try{Api.delete(apiUrl,path,accessToken);JSONObject updated=Api.request(apiUrl,"GET","/api/users/me",null,accessToken);runOnUiThread(()->{toast("Изображение удалено.");showProfile(updated);});}catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}})).show();
 }
 private void uploadProfileImage(Uri uri,int requestCode){
  int max=requestCode==4104?5*1024*1024:8*1024*1024;
  executor.execute(()->{try{String mime=getContentResolver().getType(uri);if(mime==null)mime="image/jpeg";if(!mime.equals("image/jpeg")&&!mime.equals("image/png")&&!mime.equals("image/webp"))throw new IOException("Поддерживаются только JPEG, PNG и WebP.");
   byte[] bytes=readPickedImage(uri,max);String endpoint=requestCode==4104?"/api/users/me/avatar":"/api/users/me/cover";
   JSONObject updated=Api.upload(apiUrl,endpoint,bytes,requestCode==4104?"avatar":"cover",mime,accessToken);
   runOnUiThread(()->{toast(requestCode==4104?"Аватар обновлён!":"Обложка обновлена!");showProfile(updated);});
  }catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}});
 }

 private void loadArtists(){
  buildPage("Художники","Найди автора, чьи работы тебе близки");
  feedback=message();feedback.setText("Загружаем каталог…");content.addView(feedback);
  Button refresh=button("Обновить список");content.addView(refresh);refresh.setOnClickListener(v->loadArtists());
  executor.execute(()->{try{JSONArray artists=Api.requestArray(apiUrl,"GET","/api/artists",null,null);runOnUiThread(()->renderArtists(artists));}
   catch(Exception ex){runOnUiThread(()->feedback.setText(friendlyError(ex)));}});
 }
 private void renderArtists(JSONArray artists){
  if(feedback!=null)content.removeView(feedback);
  if(artists.length()==0){content.addView(label("Пока нет зарегистрированных художников.",14,false));return;}
  for(int i=0;i<artists.length();i++){JSONObject artist=artists.optJSONObject(i);if(artist==null)continue;long id=artist.optLong("id");String name=artist.optString("displayName","Художник");
   LinearLayout item=card();item.addView(label(name,19,true));
   String tagline=artist.optString("tagline","");if(!tagline.isEmpty())item.addView(label(tagline,14,false));
   String specialization=artist.optString("specialization","");if(!specialization.isEmpty())item.addView(label("Специализация: "+specialization,13,false));
   double rating=artist.optDouble("averageRating",0);long count=artist.optLong("reviewCount",0);
   item.addView(label(count>0?String.format(java.util.Locale.getDefault(),"★ %.1f · отзывов: %d",rating,count):"Пока без отзывов",13,false));
   String bio=artist.optString("bio","");if(!bio.isEmpty())item.addView(label(bio,13,false));
   Button open=button("Открыть профиль");item.addView(open);open.setOnClickListener(v->loadPublicArtist(id));
   LinearLayout.LayoutParams lp=matchWrap();lp.bottomMargin=dp(12);content.addView(item,lp);
  }
 }
 private void loadPublicArtist(long artistId){
  buildPage("Профиль художника","Портфолио, услуги и отзывы автора");feedback=message();feedback.setText("Загружаем страницу художника…");content.addView(feedback);
  executor.execute(()->{try{
   JSONObject profile=Api.request(apiUrl,"GET","/api/artists/"+artistId,null,null);
   JSONArray reviews=Api.requestArray(apiUrl,"GET","/api/artists/"+artistId+"/reviews",null,null);
   JSONArray prices=Api.requestArray(apiUrl,"GET","/api/artists/"+artistId+"/prices",null,null);
   runOnUiThread(()->renderPublicArtist(profile,reviews,prices));
  }catch(Exception ex){runOnUiThread(()->feedback.setText(friendlyError(ex)));}});
 }
 private void renderPublicArtist(JSONObject p,JSONArray reviews,JSONArray prices){
  if(feedback!=null)content.removeView(feedback);long artistId=p.optLong("id");String name=p.optString("displayName","Художник");
  String accent=p.optString("accentColor","#482b36");try{content.setBackgroundColor(Color.parseColor(accent));}catch(Exception ignored){}
  if(p.optBoolean("coverAvailable",false)){ImageView cover=new ImageView(this);cover.setAdjustViewBounds(true);cover.setMaxHeight(dp(190));cover.setScaleType(ImageView.ScaleType.CENTER_CROP);content.addView(cover,matchWrap());loadPublicImageInto(cover,"/api/artists/"+artistId+"/cover");}
  if(p.optBoolean("avatarAvailable",false)){ImageView avatar=new ImageView(this);LinearLayout.LayoutParams avatarLp=new LinearLayout.LayoutParams(dp(104),dp(104));avatarLp.gravity=Gravity.CENTER_HORIZONTAL;avatarLp.topMargin=dp(12);avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);avatar.setBackgroundColor(BG);content.addView(avatar,avatarLp);loadPublicImageInto(avatar,"/api/artists/"+artistId+"/avatar");}
  TextView nameView=label(name,25,true);nameView.setGravity(Gravity.CENTER);content.addView(nameView);
  String tagline=p.optString("tagline","");if(!tagline.isEmpty()){TextView tag=label(tagline,15,false);tag.setGravity(Gravity.CENTER);content.addView(tag);}
  String specialization=p.optString("specialization","");if(!specialization.isEmpty())addInfo("Специализация",specialization);
  String bio=p.optString("bio","");addInfo("О художнике",bio.isEmpty()?"Художник пока не добавил описание.":bio);
  String contact=p.optString("contactInfo","");if(!contact.isEmpty())addInfo("Контакты",contact);
  double rating=p.optDouble("averageRating",0);long count=p.optLong("reviewCount",0);
  addInfo("Рейтинг",count>0?String.format(java.util.Locale.getDefault(),"★ %.1f из 5 · %d отзывов",rating,count):"Пока нет отзывов");

  TextView galleryTitle=label("Портфолио",20,true);content.addView(galleryTitle);JSONArray gallery=p.optJSONArray("gallery");
  if(gallery==null||gallery.length()==0)content.addView(label("Художник пока не опубликовал работы.",13,false));
  else for(int i=0;i<gallery.length();i++){JSONObject art=gallery.optJSONObject(i);if(art==null)continue;long artId=art.optLong("id");String artTitle=art.optString("title","Без названия");
   LinearLayout item=card();item.addView(label(artTitle,16,true));
   ImageView thumbnail=new ImageView(this);thumbnail.setAdjustViewBounds(true);thumbnail.setMaxHeight(dp(220));thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);item.addView(thumbnail,matchWrap());
   loadPublicImageInto(thumbnail,"/api/artists/"+artistId+"/gallery/"+artId+"/file");
   String desc=art.optString("description","");if(!desc.isEmpty())item.addView(label(desc,13,false));
   String category=art.optString("category","");if(!category.isEmpty())item.addView(label(category,12,false));
   Button view=button("Открыть работу");item.addView(view);view.setOnClickListener(v->previewPublicImage("/api/artists/"+artistId+"/gallery/"+artId+"/file",artTitle));content.addView(item,matchWrap());
  }

  TextView priceTitle=label("Услуги и цены",20,true);content.addView(priceTitle);
  if(prices.length()==0)content.addView(label("Прайс-лист пока пуст.",13,false));
  else for(int i=0;i<prices.length();i++){JSONObject price=prices.optJSONObject(i);if(price==null)continue;LinearLayout item=card();
   item.addView(label(price.optString("title","Услуга"),16,true));
   item.addView(label(typeName(price.optString("orderType",""))+" · "+("DETAILED".equals(price.optString("backgroundType",""))?"Детализированный фон":"Без фона"),12,false));
   if(price.optBoolean("discountActive",false)){item.addView(label(price.optString("price","—")+" ₽",13,false));item.addView(label(price.optString("effectivePrice","—")+" ₽  ·  −"+price.optInt("discountPercent")+"%",20,true));}else item.addView(label(price.optString("price","—")+" ₽",19,true));
   String description=price.optString("description","");if(!description.isEmpty())item.addView(label(description,13,false));
   content.addView(item,matchWrap());
  }
  if("CLIENT".equals(userRole)){Button create=button("＋ Заказать у этого художника");content.addView(create);create.setOnClickListener(v->showCreateOrder(artistId));}
  TextView reviewTitle=label("Отзывы клиентов",20,true);content.addView(reviewTitle);
  if(reviews.length()==0)content.addView(label("Пока отзывов нет.",13,false));
  else for(int i=0;i<reviews.length();i++){JSONObject review=reviews.optJSONObject(i);if(review==null)continue;LinearLayout item=card();
   item.addView(label(review.optString("clientName","Клиент")+" · "+review.optString("orderTitle","Заказ"),14,true));
   int stars=review.optInt("rating",0);item.addView(label("★".repeat(Math.max(0,Math.min(5,stars)))+"☆".repeat(Math.max(0,5-stars)),16,true));
   String comment=review.optString("comment","");if(!comment.isEmpty())item.addView(label(comment,14,false));
   String date=review.optString("createdAt","");if(date.length()>=10)item.addView(label(date.substring(0,10),11,false));content.addView(item,matchWrap());
  }
  Button back=button("← К каталогу художников");content.addView(back);back.setOnClickListener(v->loadArtists());
  Button orders=button("Перейти к моим заказам");content.addView(orders);orders.setOnClickListener(v->loadOrders());
 }
 private void loadPriceManager(){
  buildPage("Мой прайс-лист","Создавай собственные услуги и устанавливай цены в рублях");feedback=message();content.addView(feedback);Button add=button("＋ Добавить услугу");content.addView(add);add.setOnClickListener(v->showPriceEditor(null));Button refresh=button("Обновить прайс-лист");content.addView(refresh);refresh.setOnClickListener(v->loadPriceManager());executor.execute(()->{try{JSONArray rows=Api.requestArray(apiUrl,"GET","/api/prices",null,accessToken);runOnUiThread(()->renderPriceManager(rows));}catch(Exception ex){runOnUiThread(()->feedback.setText(friendlyError(ex)));}});
 }
 private void loadRegularClients(){
  buildPage("Постоянные клиенты","Добавляй своих заказчиков и назначай им персональные скидки");feedback=message();content.addView(feedback);
  Button add=button("＋ Добавить клиента");content.addView(add);add.setOnClickListener(v->chooseRegularClient());
  Button refresh=button("Обновить список");content.addView(refresh);refresh.setOnClickListener(v->loadRegularClients());
  executor.execute(()->{try{JSONArray rows=Api.requestArray(apiUrl,"GET","/api/artist-clients",null,accessToken);runOnUiThread(()->renderRegularClients(rows));}catch(Exception ex){runOnUiThread(()->feedback.setText(friendlyError(ex)));}});
 }
 private void renderRegularClients(JSONArray rows){
  if(feedback!=null)content.removeView(feedback);if(rows.length()==0)content.addView(label("Пока нет постоянных клиентов. Сначала клиент должен оформить заказ.",14,false));
  for(int i=0;i<rows.length();i++){JSONObject p=rows.optJSONObject(i);if(p==null)continue;long id=p.optLong("id");LinearLayout item=card();item.addView(label(p.optString("displayName","Клиент"),17,true));item.addView(label(p.optString("email",""),12,false));item.addView(label("Персональная скидка: "+p.optInt("discountPercent")+"% · "+(p.optBoolean("discountAvailable",false)?"действует":"не действует сейчас"),13,false));
   Button edit=button("Изменить скидку");item.addView(edit);edit.setOnClickListener(v->showRegularClientDiscount(p,null));
   Button remove=button("Убрать из списка");item.addView(remove);remove.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Убрать клиента?").setMessage("Скидка перестанет действовать. История заказов сохранится.").setNegativeButton("Отмена",null).setPositiveButton("Убрать",(d,w)->executor.execute(()->{try{Api.delete(apiUrl,"/api/artist-clients/"+id,accessToken);runOnUiThread(()->loadRegularClients());}catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}})).show());content.addView(item,matchWrap());
  }
  Button back=button("← В профиль");content.addView(back);back.setOnClickListener(v->executor.execute(()->{try{JSONObject p=Api.request(apiUrl,"GET","/api/users/me",null,accessToken);runOnUiThread(()->showProfile(p));}catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}}));
 }
 private void chooseRegularClient(){
  executor.execute(()->{try{JSONArray rows=Api.requestArray(apiUrl,"GET","/api/artist-clients/eligible",null,accessToken);runOnUiThread(()->{java.util.ArrayList<JSONObject> eligible=new java.util.ArrayList<>();java.util.ArrayList<String> labels=new java.util.ArrayList<>();for(int i=0;i<rows.length();i++){JSONObject p=rows.optJSONObject(i);if(p!=null&&!p.optBoolean("alreadyAdded",false)){eligible.add(p);labels.add(p.optString("displayName")+" · "+p.optString("email")+" · заказов: "+p.optLong("orderCount"));}}if(eligible.isEmpty()){toast("Новых клиентов пока нет. Сначала клиент должен оформить заказ.");return;}new AlertDialog.Builder(this).setTitle("Выбери клиента").setItems(labels.toArray(new String[0]),(d,w)->showRegularClientDiscount(null,eligible.get(w))).setNegativeButton("Отмена",null).show();});}catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}});
 }
 private void showRegularClientDiscount(JSONObject existing,JSONObject candidate){
  long clientId=existing!=null?existing.optLong("clientId"):candidate.optLong("id");String name=existing!=null?existing.optString("displayName"):candidate.optString("displayName");
  LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(18),dp(8),dp(18),dp(8));
  EditText percent=field("Скидка (0–90%)",existing==null?"":existing.optString("discountPercent"),InputType.TYPE_CLASS_NUMBER);
  EditText starts=field("Начало: ГГГГ-ММ-ДД",existing==null||existing.isNull("startsAt")?"":existing.optString("startsAt"),InputType.TYPE_CLASS_DATETIME);
  EditText ends=field("Окончание: ГГГГ-ММ-ДД",existing==null||existing.isNull("endsAt")?"":existing.optString("endsAt"),InputType.TYPE_CLASS_DATETIME);
  form.addView(percent);form.addView(starts);form.addView(ends);
  new AlertDialog.Builder(this).setTitle("Персональная скидка · "+name).setView(form).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(d,w)->{try{int value=Integer.parseInt(percent.getText().toString().trim());if(value<0||value>90)throw new IllegalArgumentException();String from=starts.getText().toString().trim(),to=ends.getText().toString().trim();if(!from.isEmpty())java.time.LocalDate.parse(from);if(!to.isEmpty())java.time.LocalDate.parse(to);JSONObject body=new JSONObject();body.put("clientId",clientId);body.put("discountPercent",value);body.put("startsAt",from.isEmpty()?JSONObject.NULL:from);body.put("endsAt",to.isEmpty()?JSONObject.NULL:to);executor.execute(()->{try{Api.request(apiUrl,existing==null?"POST":"PUT",existing==null?"/api/artist-clients":"/api/artist-clients/"+existing.optLong("id"),body,accessToken);runOnUiThread(()->{toast("Персональная скидка сохранена!");loadRegularClients();});}catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}});}catch(Exception ex){toast("Проверь скидку и даты. Скидка должна быть от 0 до 90%.");}}).show();
 }
 private void loadPromoCodes(){
   buildPage("Мои промокоды","Создавай предложения для клиентов и управляй сроком их действия");
   feedback=message();content.addView(feedback);Button add=button("＋ Создать промокод");content.addView(add);add.setOnClickListener(v->showPromoEditor(null));
   executor.execute(()->{try{JSONArray rows=Api.requestArray(apiUrl,"GET","/api/coupons",null,accessToken);runOnUiThread(()->renderPromoCodes(rows));}catch(Exception ex){runOnUiThread(()->feedback.setText(friendlyError(ex)));}});
  }
  private void renderPromoCodes(JSONArray rows){
   if(feedback!=null)content.removeView(feedback);if(rows.length()==0)content.addView(label("Промокодов пока нет. Создай первый!",14,false));
   for(int i=0;i<rows.length();i++){JSONObject p=rows.optJSONObject(i);if(p==null)continue;long id=p.optLong("id");LinearLayout item=card();item.addView(label(p.optString("code",""),19,true));item.addView(label("Скидка "+p.optInt("discountPercent")+"% · использован "+p.optInt("usedCount")+"/"+(p.isNull("maxUses")?"∞":p.optString("maxUses")),13,false));String period=(p.optString("startsAt","").isEmpty()?"Сразу":p.optString("startsAt"))+" — "+(p.optString("endsAt","").isEmpty()?"без даты окончания":p.optString("endsAt"));item.addView(label(period,12,false));item.addView(label(p.optBoolean("available",false)?"Промокод действует":"Пока не действует или лимит исчерпан",12,false));
    Button edit=button("Изменить");item.addView(edit);edit.setOnClickListener(v->showPromoEditor(p));Button remove=button("Отключить промокод");item.addView(remove);remove.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Отключить промокод?").setMessage("Клиенты больше не смогут применить этот код.").setNegativeButton("Отмена",null).setPositiveButton("Отключить",(dialog,which)->executor.execute(()->{try{Api.delete(apiUrl,"/api/coupons/"+id,accessToken);runOnUiThread(()->{toast("Промокод отключён.");loadPromoCodes();});}catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}})).show());content.addView(item,matchWrap());
   }
   Button back=button("← В профиль");content.addView(back);back.setOnClickListener(v->executor.execute(()->{try{JSONObject p=Api.request(apiUrl,"GET","/api/users/me",null,accessToken);runOnUiThread(()->showProfile(p));}catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}}));
  }
  private void showPromoEditor(JSONObject existing){
   buildPage(existing==null?"Новый промокод":"Редактирование промокода","Код действует только для заказов у тебя");
   EditText code=field("Код (например ART15)",existing==null?"":existing.optString("code",""),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
   EditText percent=field("Размер скидки в процентах (1–90)",existing==null?"":existing.optString("discountPercent",""),InputType.TYPE_CLASS_NUMBER);
   EditText starts=field("Начало действия: ГГГГ-ММ-ДД",existing==null?"":existing.optString("startsAt",""),InputType.TYPE_CLASS_DATETIME);
   EditText ends=field("Окончание действия: ГГГГ-ММ-ДД",existing==null?"":existing.optString("endsAt",""),InputType.TYPE_CLASS_DATETIME);
   EditText limit=field("Лимит использований (пусто — без лимита)",existing==null||existing.isNull("maxUses")?"":existing.optString("maxUses",""),InputType.TYPE_CLASS_NUMBER);
   content.addView(label("Промокод",14,true));content.addView(code);content.addView(label("Скидка",14,true));content.addView(percent);content.addView(label("Период действия",14,true));content.addView(starts);content.addView(ends);content.addView(label("Лимит использований",14,true));content.addView(limit);
   TextView hint=message();hint.setText("Код от 3 до 32 символов: латинские буквы, цифры, дефис или подчёркивание. Каждый клиент сможет применить его один раз.");content.addView(hint);
   Button save=button(existing==null?"Создать промокод":"Сохранить изменения");content.addView(save);
   save.setOnClickListener(v->{String c=code.getText().toString().trim(),pc=percent.getText().toString().trim(),from=starts.getText().toString().trim(),to=ends.getText().toString().trim(),max=limit.getText().toString().trim();if(!c.matches("[A-Za-z0-9_-]{3,32}")){hint.setText("Код должен содержать 3–32 латинских символа, цифры, дефис или подчёркивание.");return;}
    Integer discountValue,maxValue;try{discountValue=Integer.valueOf(pc);if(discountValue<1||discountValue>90)throw new NumberFormatException();maxValue=max.isEmpty()?null:Integer.valueOf(max);if(maxValue!=null&&maxValue<1)throw new NumberFormatException();java.time.LocalDate st=from.isEmpty()?null:java.time.LocalDate.parse(from),en=to.isEmpty()?null:java.time.LocalDate.parse(to);if(st!=null&&en!=null&&en.isBefore(st))throw new IllegalArgumentException("Дата окончания должна быть не раньше начала.");}catch(Exception ex){hint.setText(ex instanceof IllegalArgumentException?ex.getMessage():"Проверь скидку, лимит и даты в формате ГГГГ-ММ-ДД.");return;}
    JSONObject body=new JSONObject();try{body.put("code",c);body.put("discountPercent",discountValue);body.put("startsAt",from.isEmpty()?JSONObject.NULL:from);body.put("endsAt",to.isEmpty()?JSONObject.NULL:to);body.put("maxUses",maxValue==null?JSONObject.NULL:maxValue);}catch(Exception ex){hint.setText("Не удалось подготовить промокод.");return;}
    save.setEnabled(false);executor.execute(()->{try{Api.request(apiUrl,existing==null?"POST":"PUT",existing==null?"/api/coupons":"/api/coupons/"+existing.optLong("id"),body,accessToken);runOnUiThread(()->{toast(existing==null?"Промокод создан!":"Промокод обновлён!");loadPromoCodes();});}catch(Exception ex){runOnUiThread(()->{save.setEnabled(true);hint.setText(friendlyError(ex));});}});
   });
   Button cancel=button("← К промокодам");content.addView(cancel);cancel.setOnClickListener(v->loadPromoCodes());
  }
  private void renderPriceManager(JSONArray rows){if(feedback!=null)content.removeView(feedback);if(rows.length()==0)content.addView(label("Пока нет услуг. Добавь первую позицию в прайс-лист.",14,false));for(int i=0;i<rows.length();i++){JSONObject p=rows.optJSONObject(i);if(p==null)continue;long id=p.optLong("id");LinearLayout item=card();item.addView(label(p.optString("title","Услуга"),17,true));item.addView(label(typeName(p.optString("orderType",""))+" · "+("DETAILED".equals(p.optString("backgroundType"))?"Детализированный фон":"Без фона"),12,false));if(p.optBoolean("discountActive",false)){item.addView(label(p.optString("price","—")+" ₽",13,false));item.addView(label(p.optString("effectivePrice","—")+" ₽  ·  −"+p.optInt("discountPercent")+"%",20,true));}else if(p.optInt("discountPercent",0)>0){item.addView(label(p.optString("price","—")+" ₽ · скидка "+p.optInt("discountPercent")+"% с "+p.optString("discountStartsAt","")+" по "+p.optString("discountEndsAt",""),13,false));}else item.addView(label(p.optString("price","—")+" ₽",19,true));String d=p.optString("description","");if(!d.isEmpty())item.addView(label(d,13,false));Button edit=button("Изменить");item.addView(edit);edit.setOnClickListener(v->showPriceEditor(p));Button remove=button("Удалить из прайс-листа");item.addView(remove);remove.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Убрать услугу?").setMessage("Она перестанет отображаться клиентам. Созданные заказы сохранят свою цену.").setNegativeButton("Отмена",null).setPositiveButton("Убрать",(d0,w)->executor.execute(()->{try{Api.delete(apiUrl,"/api/prices/"+id,accessToken);runOnUiThread(()->{toast("Услуга удалена.");loadPriceManager();});}catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}})).show());content.addView(item,matchWrap());}Button back=button("← В профиль");content.addView(back);back.setOnClickListener(v->executor.execute(()->{try{JSONObject p=Api.request(apiUrl,"GET","/api/users/me",null,accessToken);runOnUiThread(()->showProfile(p));}catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}}));
 }
 private void showPriceEditor(JSONObject existing){
   buildPage(existing==null?"Новая услуга":"Редактирование услуги","Настрой цену и параметры своей работы");
   EditText title=field("Название услуги",existing==null?"":existing.optString("title",""),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
   EditText price=field("Цена в рублях",existing==null?"":existing.optString("price",""),InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
   EditText description=field("Описание и что входит в услугу",existing==null?"":existing.optString("description",""),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
   EditText discount=field("Скидка в процентах (1–90)",existing==null||existing.isNull("discountPercent")?"":existing.optString("discountPercent",""),InputType.TYPE_CLASS_NUMBER);
   EditText starts=field("Начало акции: ГГГГ-ММ-ДД",existing==null?"":existing.optString("discountStartsAt",""),InputType.TYPE_CLASS_DATETIME);
   EditText ends=field("Окончание акции: ГГГГ-ММ-ДД",existing==null?"":existing.optString("discountEndsAt",""),InputType.TYPE_CLASS_DATETIME);
   Spinner type=spinner();setSpinner(type,new String[]{"Скетч","Лайнарт","Цветная работа","Полная иллюстрация"});Spinner bg=spinner();setSpinner(bg,new String[]{"Без фона","Детализированный фон"});
   if(existing!=null){type.setSelection(typeIndex(existing.optString("orderType","SKETCH")));bg.setSelection("DETAILED".equals(existing.optString("backgroundType"))?1:0);}
   content.addView(label("Название",14,true));content.addView(title);content.addView(label("Тип работы",14,true));content.addView(type);content.addView(label("Фон",14,true));content.addView(bg);content.addView(label("Обычная стоимость",14,true));content.addView(price);content.addView(label("Скидка",14,true));content.addView(discount);content.addView(label("Период акции (необязательно)",14,true));content.addView(starts);content.addView(ends);content.addView(label("Описание",14,true));content.addView(description);
   TextView hint=message();hint.setText("Скидка от 1 до 90%. Даты в формате ГГГГ-ММ-ДД включительно. Оставь скидку пустой, чтобы отключить акцию.");content.addView(hint);
   Button save=button(existing==null?"Добавить услугу":"Сохранить изменения");content.addView(save);
   save.setOnClickListener(v->{String t=title.getText().toString().trim(),amount=price.getText().toString().trim().replace(',','.'),desc=description.getText().toString().trim(),pct=discount.getText().toString().trim(),from=starts.getText().toString().trim(),to=ends.getText().toString().trim();
    if(t.isEmpty()||t.length()>120||desc.length()>500){toast("Проверь название и описание.");return;}
    java.math.BigDecimal n;try{n=new java.math.BigDecimal(amount);if(n.signum()<=0||n.scale()>2||n.precision()-n.scale()>8)throw new NumberFormatException();}catch(Exception ex){toast("Укажи корректную цену.");return;}
    Integer percent=null;try{if(!pct.isEmpty()){percent=Integer.valueOf(pct);if(percent<1||percent>90)throw new NumberFormatException();}if(percent==null&&(!from.isEmpty()||!to.isEmpty()))throw new IllegalArgumentException("Для дат сначала укажи процент скидки.");java.time.LocalDate st=from.isEmpty()?null:java.time.LocalDate.parse(from),en=to.isEmpty()?null:java.time.LocalDate.parse(to);if(st!=null&&en!=null&&en.isBefore(st))throw new IllegalArgumentException("Дата окончания должна быть не раньше начала.");}catch(Exception ex){hint.setText(ex instanceof IllegalArgumentException?ex.getMessage():"Проверь процент и даты акции (ГГГГ-ММ-ДД).");return;}
    String[] types={"SKETCH","LINEART","FULL_COLOR","FULL_ILLUSTRATION"};JSONObject body=new JSONObject();try{body.put("title",t);body.put("orderType",types[type.getSelectedItemPosition()]);body.put("backgroundType",bg.getSelectedItemPosition()==1?"DETAILED":"NONE");body.put("price",n);body.put("description",desc);body.put("discountPercent",percent==null?JSONObject.NULL:percent);body.put("discountStartsAt",from.isEmpty()?JSONObject.NULL:from);body.put("discountEndsAt",to.isEmpty()?JSONObject.NULL:to);}catch(Exception ex){toast("Не удалось подготовить услугу.");return;}
    save.setEnabled(false);executor.execute(()->{try{Api.request(apiUrl,existing==null?"POST":"PUT",existing==null?"/api/prices":"/api/prices/"+existing.optLong("id"),body,accessToken);runOnUiThread(()->{toast(existing==null?"Услуга добавлена!":"Изменения сохранены!");loadPriceManager();});}catch(Exception ex){runOnUiThread(()->{save.setEnabled(true);hint.setText(friendlyError(ex));});}});
   });
   Button cancel=button("← К прайс-листу");content.addView(cancel);cancel.setOnClickListener(v->loadPriceManager());
  }
  private void loadPublicImageInto(ImageView target,String path){
  executor.execute(()->{try{byte[] bytes=Api.download(apiUrl,path,null);android.graphics.Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length);runOnUiThread(()->{if(bitmap!=null)target.setImageBitmap(bitmap);});}catch(Exception ex){android.util.Log.w("ArtManager","Не удалось загрузить изображение профиля",ex);}});
 }
 private void previewPublicImage(String path,String title){
  toast("Загружаем изображение…");executor.execute(()->{try{byte[] bytes=Api.download(apiUrl,path,null);android.graphics.Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
   runOnUiThread(()->{if(bitmap==null){toast("Не удалось открыть изображение.");return;}ImageView image=new ImageView(this);image.setImageBitmap(bitmap);image.setAdjustViewBounds(true);image.setMaxHeight(dp(560));image.setScaleType(ImageView.ScaleType.FIT_CENTER);new AlertDialog.Builder(this).setTitle(title).setView(image).setPositiveButton("Закрыть",null).show();});}
   catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}});
 }
 private void loadOrders() {
  buildPage("Мои заказы","Твои проекты и их текущие статусы");
  feedback=message(); feedback.setText("Загружаем заказы…"); content.addView(feedback);
  if("CLIENT".equals(userRole)){Button create=button("＋ Создать заказ");content.addView(create);create.setOnClickListener(v->showCreateOrder());}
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
  executor.execute(()->{try{JSONObject order=Api.request(apiUrl,"GET","/api/orders/"+id,null,accessToken);JSONArray messages=Api.requestArray(apiUrl,"GET","/api/orders/"+id+"/messages",null,accessToken);JSONArray refs=Api.requestArray(apiUrl,"GET","/api/orders/"+id+"/references",null,accessToken);runOnUiThread(()->renderOrder(order,messages,refs));}
   catch(Exception ex){runOnUiThread(()->feedback.setText(friendlyError(ex)));}});
 }
 private void renderOrder(JSONObject o,JSONArray messages,JSONArray refs) {
  currentOrder=o;content.removeView(feedback);
  addInfo("Название",o.optString("title","—"));addInfo("Статус",statusName(o.optString("status","")));
  addInfo("Тип работы",typeName(o.optString("orderType",""))+" · "+("DETAILED".equals(o.optString("backgroundType"))?"Детализированный фон":"Без фона"));
  addInfo("Описание",o.optString("description","—"));
  String character=o.optString("characterDetails","");if(!character.isEmpty())addInfo("Персонаж",character);
  addInfo("Клиент",o.optString("clientName","—"));addInfo("Художник",o.optString("artistName","—"));
  addInfo("Стоимость",o.isNull("agreedPrice")?"Не указана":o.optString("agreedPrice")+" ₽");
   if(!o.isNull("couponCode"))addInfo("Промокод"," "+o.optString("couponCode")+" · скидка "+o.optInt("couponDiscountPercent")+"% (−"+o.optString("couponDiscountAmount","0")+" ₽)");
  String due=o.optString("dueDate","");addInfo("Срок",due.isEmpty()?"Пока не назначен":due);
  if("ARTIST".equals(userRole))renderStatusActions(o);
  TextView refTitle=label("Референсы и изображения",17,true);content.addView(refTitle);
  Button upload=button("＋ Прикрепить изображение");content.addView(upload);upload.setOnClickListener(v->pickReference());
  renderReferences(refs);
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
  Button attach=button("＋ Прикрепить файл (изображение или PDF)");content.addView(attach);attach.setOnClickListener(v->pickChatAttachment());
  LinearLayout chatFiles=card();content.addView(label("Вложения переписки",15,true));content.addView(chatFiles,matchWrap());loadChatAttachments(chatFiles);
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
   boolean own=m.optLong("authorId",-1)==currentUserId;
   LinearLayout bubble=new LinearLayout(this);bubble.setOrientation(LinearLayout.VERTICAL);bubble.setPadding(dp(12),dp(10),dp(12),dp(10));bubble.setBackgroundColor(BG);
   bubble.addView(label(author+type+"\n"+m.optString("body",""),14,false));
   String stamp=m.optString("createdAt","");if(!m.isNull("editedAt"))stamp+=" · изменено";bubble.addView(label(stamp,10,false));
   if(own){LinearLayout actions=new LinearLayout(this);Button edit=button("Изменить"),remove=button("Удалить");actions.addView(edit);actions.addView(remove);bubble.addView(actions);edit.setOnClickListener(v->editChatMessage(m));remove.setOnClickListener(v->deleteChatMessage(m.optLong("id")));}
   LinearLayout.LayoutParams lp=matchWrap();lp.bottomMargin=dp(8);box.addView(bubble,lp);
  }
 }

   private void editChatMessage(JSONObject message){
   EditText input=field("Текст сообщения",message.optString("body",""),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
   new AlertDialog.Builder(this).setTitle("Изменить сообщение").setView(input).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(dialog,which)->{
    String value=input.getText().toString().trim();if(value.isEmpty()){toast("Сообщение не может быть пустым.");return;}
    JSONObject body=new JSONObject();try{body.put("body",value);}catch(Exception ignored){}
    executor.execute(()->{try{Api.request(apiUrl,"PATCH","/api/orders/"+currentOrderId+"/messages/"+message.optLong("id"),body,accessToken);JSONArray fresh=Api.requestArray(apiUrl,"GET","/api/orders/"+currentOrderId+"/messages",null,accessToken);runOnUiThread(()->showChat(fresh));}catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}});
   }).show();
  }
  private void deleteChatMessage(long id){
   new AlertDialog.Builder(this).setTitle("Удалить сообщение?").setMessage("Оно исчезнет из переписки у обоих участников.").setNegativeButton("Отмена",null).setPositiveButton("Удалить",(dialog,which)->executor.execute(()->{try{Api.delete(apiUrl,"/api/orders/"+currentOrderId+"/messages/"+id,accessToken);JSONArray fresh=Api.requestArray(apiUrl,"GET","/api/orders/"+currentOrderId+"/messages",null,accessToken);runOnUiThread(()->showChat(fresh));}catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}})).show();
  }
  private void pickChatAttachment(){
   Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("*/*");intent.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/jpeg","image/png","image/webp","application/pdf"});startActivityForResult(intent,4106);
  }
  private void uploadChatAttachment(Uri uri){
   toast("Прикрепляем файл…");executor.execute(()->{try{String mime=getContentResolver().getType(uri);if(mime==null)throw new IOException("Не удалось определить тип файла.");byte[] bytes=readPickedImage(uri,10*1024*1024);Api.upload(apiUrl,"/api/orders/"+currentOrderId+"/attachments",bytes,"attachment",mime,accessToken);JSONArray updated=Api.requestArray(apiUrl,"GET","/api/orders/"+currentOrderId+"/messages",null,accessToken);runOnUiThread(()->{toast("Файл прикреплён к переписке!");showChat(updated);});}catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}});
  }
  private void loadChatAttachments(LinearLayout box){
   executor.execute(()->{try{JSONArray rows=Api.requestArray(apiUrl,"GET","/api/orders/"+currentOrderId+"/attachments",null,accessToken);runOnUiThread(()->{box.removeAllViews();if(rows.length()==0){box.addView(label("Пока нет вложений.",12,false));return;}for(int i=0;i<rows.length();i++){JSONObject file=rows.optJSONObject(i);if(file==null)continue;long id=file.optLong("id");String name=file.optString("filename","Файл"),mime=file.optString("contentType","");Button item=button((mime.startsWith("image/")?"▧ ":"PDF · ")+name+" · "+(file.optLong("sizeBytes")/1024)+" КБ");box.addView(item);item.setOnClickListener(v->{if(mime.startsWith("image/"))executor.execute(()->{try{byte[] bytes=Api.download(apiUrl,"/api/orders/"+currentOrderId+"/attachments/"+id+"/file",accessToken);android.graphics.Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length);runOnUiThread(()->{if(bitmap==null){toast("Не удалось открыть изображение.");return;}ImageView image=new ImageView(this);image.setImageBitmap(bitmap);image.setAdjustViewBounds(true);image.setMaxHeight(dp(520));new AlertDialog.Builder(this).setTitle(name).setView(image).setPositiveButton("Закрыть",null).show();});}catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}});else toast("PDF можно открыть из версии Windows ArtManager.");});}});}catch(Exception ex){runOnUiThread(()->box.addView(label(friendlyError(ex),12,false)));}});
  }
private void showCreateOrder(){showCreateOrder(-1L);}
 private void showCreateOrder(long preferredArtistId) {
  buildPage("Новый заказ","Выбери художника и опиши свою идею");
  feedback=message();feedback.setText("Загружаем художников и прайс-листы…");content.addView(feedback);
  executor.execute(()->{try{JSONArray artists=Api.requestArray(apiUrl,"GET","/api/artists",null,null);JSONArray prices=preferredArtistId>0?Api.requestArray(apiUrl,"GET","/api/artists/"+preferredArtistId+"/prices",null,null):new JSONArray();runOnUiThread(()->renderCreateOrder(artists,prices,preferredArtistId));}
   catch(Exception ex){runOnUiThread(()->feedback.setText(friendlyError(ex)));}});
 }
 private void setPriceSpinner(Spinner spinner,JSONArray prices){String[] names=new String[prices.length()+1];names[0]="Без выбранной услуги";for(int i=0;i<prices.length();i++){JSONObject p=prices.optJSONObject(i);names[i+1]=p==null?"Услуга":p.optString("title","Услуга")+" — "+(p.optBoolean("discountActive",false)?p.optString("effectivePrice",p.optString("price"))+" ₽ (−"+p.optInt("discountPercent")+"%, было "+p.optString("price")+" ₽)":p.optString("price")+" ₽");}setSpinner(spinner,names);}
 private void renderCreateOrder(JSONArray artists,JSONArray prices,long preferredArtistId) {
   final JSONArray[] selectedPrices={prices};
  content.removeView(feedback);
  if(artists.length()==0){content.addView(message());toast("Пока нет доступных художников.");return;}
  EditText title=field("Название заказа","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
  EditText description=field("Опиши, что нужно нарисовать","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
  EditText character=field("Персонаж и дополнительные детали (необязательно)","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
   EditText couponCode=field("Промокод (необязательно)","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
  content.addView(title);content.addView(label("Художник",14,true));
  Spinner artistSpinner=spinner();String[] artistNames=new String[artists.length()];
  for(int i=0;i<artists.length();i++){JSONObject a=artists.optJSONObject(i);artistNames[i]=a==null?"Художник":a.optString("displayName","Художник");}
  setSpinner(artistSpinner,artistNames);
  if(preferredArtistId>0){for(int i=0;i<artists.length();i++){JSONObject a=artists.optJSONObject(i);if(a!=null&&a.optLong("id")==preferredArtistId){artistSpinner.setSelection(i);break;}}}
  content.addView(artistSpinner);
  content.addView(label("Услуга из прайс-листа",14,true));
  Spinner priceSpinner=spinner();setPriceSpinner(priceSpinner,prices);content.addView(priceSpinner);
  artistSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
   @Override public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){JSONObject selected=artists.optJSONObject(position);if(selected==null)return;priceSpinner.setEnabled(false);executor.execute(()->{try{JSONArray own=Api.requestArray(apiUrl,"GET","/api/artists/"+selected.optLong("id")+"/prices",null,null);runOnUiThread(()->{selectedPrices[0]=own;setPriceSpinner(priceSpinner,own);priceSpinner.setEnabled(true);});}catch(Exception ex){runOnUiThread(()->{setPriceSpinner(priceSpinner,new JSONArray());priceSpinner.setEnabled(true);toast(friendlyError(ex));});}});}
   @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
  });
  content.addView(label("Тип работы",14,true));Spinner typeSpinner=spinner();setSpinner(typeSpinner,new String[]{"Скетч","Лайнарт","Цветная работа","Полная иллюстрация"});content.addView(typeSpinner);
  content.addView(label("Фон",14,true));Spinner bgSpinner=spinner();setSpinner(bgSpinner,new String[]{"Без фона","Детализированный"});content.addView(bgSpinner);
   content.addView(label("Промокод (необязательно)",14,true));content.addView(couponCode);
  priceSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
   @Override public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id){if(pos>0){JSONObject item=selectedPrices[0].optJSONObject(pos-1);if(item!=null){typeSpinner.setSelection(typeIndex(item.optString("orderType","SKETCH")));bgSpinner.setSelection("DETAILED".equals(item.optString("backgroundType"))?1:0);}}}
   @Override public void onNothingSelected(android.widget.AdapterView<?> p){}
  });
  Button send=button("Отправить заказ");content.addView(send);
  send.setOnClickListener(v->{String t=title.getText().toString().trim(),d=description.getText().toString().trim();if(t.isEmpty()||d.isEmpty()){toast("Заполни название и описание заказа.");return;}
   JSONObject artist=artists.optJSONObject(artistSpinner.getSelectedItemPosition());if(artist==null)return;
   String[] types={"SKETCH","LINEART","FULL_COLOR","FULL_ILLUSTRATION"};
   JSONObject body=new JSONObject();try{body.put("title",t);body.put("description",d);body.put("characterDetails",character.getText().toString().trim());body.put("artistId",artist.optLong("id"));body.put("orderType",types[typeSpinner.getSelectedItemPosition()]);body.put("backgroundType",bgSpinner.getSelectedItemPosition()==1?"DETAILED":"NONE");
    int selected=priceSpinner.getSelectedItemPosition();if(selected>0){JSONObject price=selectedPrices[0].optJSONObject(selected-1);if(price!=null)body.put("priceItemId",price.optLong("id"));}if(!couponCode.getText().toString().trim().isEmpty())body.put("couponCode",couponCode.getText().toString().trim());
   }catch(Exception ex){toast("Не удалось подготовить заказ.");return;}
   send.setEnabled(false);executor.execute(()->{try{JSONObject created=Api.request(apiUrl,"POST","/api/orders",body,accessToken);long id=created.optLong("id");runOnUiThread(()->{toast("Заказ создан! Теперь можно прикрепить референсы.");loadOrder(id);});}
    catch(Exception ex){runOnUiThread(()->{send.setEnabled(true);toast(friendlyError(ex));});}});
  });
  Button cancel=button("← Назад");content.addView(cancel);cancel.setOnClickListener(v->showProfileFromOrders());
 }
 private void showProfileFromOrders(){loadOrders();}
 private int typeIndex(String value){switch(value){case "LINEART":return 1;case "FULL_COLOR":return 2;case "FULL_ILLUSTRATION":return 3;default:return 0;}}
 private Spinner spinner(){Spinner s=new Spinner(this);s.setBackgroundColor(CARD);return s;}
 private void setSpinner(Spinner s,String[] values){ArrayAdapter<String>a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,values);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);}
 private void pickReference(){Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("image/*");startActivityForResult(intent,4102);}
 @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
  super.onActivityResult(requestCode,resultCode,data);if(resultCode!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();if(requestCode==4102){uploadReference(uri);return;}if(requestCode==4103){uploadGalleryArtwork(uri);return;}if(requestCode==4104||requestCode==4105){uploadProfileImage(uri,requestCode);return;}if(requestCode==4106){uploadChatAttachment(uri);return;}
 }
 private byte[] readPickedImage(Uri uri)throws Exception{return readPickedImage(uri,10*1024*1024);}
 private byte[] readPickedImage(Uri uri,int maxBytes)throws Exception{try(java.io.InputStream in=getContentResolver().openInputStream(uri);java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
  if(in==null)throw new IOException("Не удалось открыть изображение.");byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){out.write(buffer,0,n);if(out.size()>maxBytes)throw new IOException("Файл слишком большой. Максимум: "+(maxBytes/(1024*1024))+" МБ.");}return out.toByteArray();}}
 private void uploadReference(Uri uri){toast("Загружаем изображение…");executor.execute(()->{try{String mime=getContentResolver().getType(uri);if(mime==null)mime="image/jpeg";Api.upload(apiUrl,"/api/orders/"+currentOrderId+"/references",readPickedImage(uri),"reference",mime,accessToken);runOnUiThread(()->{toast("Референс прикреплён!");loadOrder(currentOrderId);});}catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}});}
 private void uploadGalleryArtwork(Uri uri){toast("Публикуем работу в галерее…");executor.execute(()->{try{String mime=getContentResolver().getType(uri);if(mime==null)mime="image/jpeg";JSONObject fields=new JSONObject();fields.put("title",pendingGalleryTitle);fields.put("description",pendingGalleryDescription);fields.put("category",pendingGalleryCategory);Api.upload(apiUrl,"/api/gallery",readPickedImage(uri),"artwork",mime,accessToken,fields);runOnUiThread(()->{toast("Работа добавлена в галерею!");loadGallery();});}catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}});}
 private void renderReferences(JSONArray refs){if(refs.length()==0){content.addView(label("Пока нет прикреплённых изображений.",13,false));return;}
  for(int i=0;i<refs.length();i++){JSONObject ref=refs.optJSONObject(i);if(ref==null)continue;long id=ref.optLong("id");Button open=button("Изображение: "+ref.optString("filename","референс"));content.addView(open);open.setOnClickListener(v->previewReference(id,ref.optString("filename","Референс")));}}
 private void previewReference(long id,String filename){toast("Загружаем изображение…");executor.execute(()->{try{byte[] bytes=Api.download(apiUrl,"/api/orders/"+currentOrderId+"/references/"+id+"/file",accessToken);android.graphics.Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length);runOnUiThread(()->{if(bitmap==null){toast("Не удалось открыть изображение.");return;}ImageView image=new ImageView(this);image.setImageBitmap(bitmap);image.setAdjustViewBounds(true);image.setMaxHeight(dp(520));new AlertDialog.Builder(this).setTitle(filename).setView(image).setPositiveButton("Закрыть",null).show();});}
  catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}});}

 private void loadGallery(){
  buildPage("Галерея работ","Портфолио художника и опубликованные иллюстрации");
  feedback=message();feedback.setText("Загружаем галерею…");content.addView(feedback);
  if("ARTIST".equals(userRole)){Button add=button("＋ Добавить готовую работу");content.addView(add);add.setOnClickListener(v->showGalleryUpload());}
  content.addView(label("Фильтр по категориям",14,true));
  Spinner filter=spinner();String[] filters={"Все категории","Персонажи","Портреты","Фэнтези","Чиби","Фоны","Другое"};setSpinner(filter,filters);content.addView(filter);
  LinearLayout results=new LinearLayout(this);results.setOrientation(LinearLayout.VERTICAL);content.addView(results);
  Button refresh=button("Обновить галерею");content.addView(refresh);refresh.setOnClickListener(v->loadGallery());
  final JSONArray[] loaded={null};
  filter.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
   public void onNothingSelected(android.widget.AdapterView<?> parent){}
   public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){
    if(loaded[0]!=null)renderGallery(loaded[0],position==0?"":filters[position],results);
   }
  });
  executor.execute(()->{try{JSONArray works=Api.requestArray(apiUrl,"GET","/api/gallery",null,accessToken);runOnUiThread(()->{loaded[0]=works;if(feedback!=null&&feedback.getParent()==content)content.removeView(feedback);renderGallery(works,filters[filter.getSelectedItemPosition()].equals("Все категории")?"":filters[filter.getSelectedItemPosition()],results);});}catch(Exception ex){runOnUiThread(()->feedback.setText(friendlyError(ex)));}});
 }
 private void renderGallery(JSONArray works,String selectedCategory,LinearLayout results){
  results.removeAllViews();
  if(works.length()==0){results.addView(label("Здесь пока нет работ. Галерея скоро наполнится творчеством!",14,false));return;}
  int shown=0;
  for(int i=0;i<works.length();i++){JSONObject work=works.optJSONObject(i);if(work==null)continue;
   String category=work.optString("category","");if(!selectedCategory.isEmpty()&&!selectedCategory.equals(category))continue;
   shown++;long id=work.optLong("id");String title=work.optString("title","Без названия");LinearLayout item=card();
   LinearLayout top=new LinearLayout(this);top.setOrientation(LinearLayout.HORIZONTAL);top.setGravity(Gravity.CENTER_VERTICAL);
   ImageView thumbnail=new ImageView(this);thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);thumbnail.setBackgroundColor(CARD);
   LinearLayout.LayoutParams imageLp=new LinearLayout.LayoutParams(dp(112),dp(112));imageLp.rightMargin=dp(12);top.addView(thumbnail,imageLp);
   LinearLayout textColumn=new LinearLayout(this);textColumn.setOrientation(LinearLayout.VERTICAL);textColumn.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
   textColumn.addView(label((work.optBoolean("featured",false)?"★ ":"")+title,17,true));
   String description=work.optString("description","");if(!description.isEmpty())textColumn.addView(label(description,13,false));
   if(!category.isEmpty())textColumn.addView(label("Категория: "+category,12,false));
   textColumn.addView(label("ARTIST".equals(userRole)?(work.optBoolean("publicVisible",true)?"Опубликовано для клиентов":"Приватная работа"):"Работа художника: "+work.optString("artistName",""),12,false));
   top.addView(textColumn);item.addView(top);
   android.graphics.Bitmap cached=galleryThumbnailCache.get(id);
   if(cached!=null)thumbnail.setImageBitmap(cached);else{
    thumbnail.setImageDrawable(null);
    if(galleryThumbnailLoading.add(id))executor.execute(()->{try{byte[] bytes=Api.download(apiUrl,"/api/gallery/"+id+"/file",accessToken);android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();options.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);int sample=1;while(options.outWidth/sample>320||options.outHeight/sample>320)sample*=2;options.inJustDecodeBounds=false;options.inSampleSize=sample;android.graphics.Bitmap bitmap=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);if(bitmap!=null)galleryThumbnailCache.put(id,bitmap);runOnUiThread(()->{galleryThumbnailLoading.remove(id);if(bitmap!=null&&thumbnail.getParent()!=null)thumbnail.setImageBitmap(bitmap);});}catch(Exception ex){galleryThumbnailLoading.remove(id);}});
   }
   Button preview=button("Открыть работу");item.addView(preview);final int artworkIndex=i;preview.setOnClickListener(v->previewArtwork(works,artworkIndex));
   if("ARTIST".equals(userRole)){
    Button presentation=button("Настроить портфолио");item.addView(presentation);presentation.setOnClickListener(v->editArtworkPresentation(work));
    Button visibility=button(work.optBoolean("publicVisible",true)?"Скрыть от клиентов":"Опубликовать для клиентов");item.addView(visibility);visibility.setOnClickListener(v->setArtworkVisibility(work,!work.optBoolean("publicVisible",true)));
    Button remove=button("Удалить работу");item.addView(remove);remove.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Удалить работу?").setMessage("Иллюстрация «"+title+"» будет удалена из галереи.").setNegativeButton("Отмена",null).setPositiveButton("Удалить",(dialog,w)->deleteArtwork(id)).show());
   }
   LinearLayout.LayoutParams lp=matchWrap();lp.bottomMargin=dp(12);results.addView(item,lp);
  }
  if(shown==0)results.addView(label("В этой категории пока нет работ.",14,false));
 }
 private void editArtworkPresentation(JSONObject work){
  LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(8),dp(4),dp(8),dp(4));
  form.addView(label("Категория работы",14,true));Spinner category=spinner();String[] values={"Без категории","Персонажи","Портреты","Фэнтези","Чиби","Фоны","Другое"};setSpinner(category,values);
  String current=work.optString("category","");for(int i=0;i<values.length;i++)if(values[i].equals(current)){category.setSelection(i);break;}
  CheckBox visible=new CheckBox(this);visible.setText("Показывать в публичном портфолио");visible.setTextColor(TEXT);visible.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));visible.setChecked(work.optBoolean("publicVisible",true));form.addView(visible);
  CheckBox featured=new CheckBox(this);featured.setText("★ Избранная работа");featured.setTextColor(TEXT);featured.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));featured.setChecked(work.optBoolean("featured",false));form.addView(featured);
  EditText order=field("Порядок отображения (0 — выше)",String.valueOf(work.optInt("displayOrder",0)),InputType.TYPE_CLASS_NUMBER);form.addView(order);
  new AlertDialog.Builder(this).setTitle("Оформление портфолио").setView(form).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(dialog,which)->{
   int displayOrder;try{displayOrder=Integer.parseInt(order.getText().toString().trim());if(displayOrder<0||displayOrder>10000)throw new NumberFormatException();}catch(Exception ex){toast("Порядок должен быть числом от 0 до 10000.");return;}
   JSONObject body=new JSONObject();try{body.put("publicVisible",visible.isChecked());body.put("featured",featured.isChecked());body.put("displayOrder",displayOrder);body.put("category",category.getSelectedItemPosition()==0?"":values[category.getSelectedItemPosition()]);}catch(Exception ex){toast("Не удалось подготовить настройки.");return;}
   executor.execute(()->{try{Api.request(apiUrl,"PATCH","/api/gallery/"+work.optLong("id")+"/presentation",body,accessToken);runOnUiThread(()->{toast("Портфолио обновлено!");loadGallery();});}catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}});
  }).show();
 }
 private void showGalleryUpload(){
  buildPage("Новая работа","Добавь иллюстрацию в своё портфолио");EditText title=field("Название работы","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
  EditText description=field("Описание (необязательно)","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);content.addView(title);content.addView(description);content.addView(label("Категория",14,true));
  Spinner categories=spinner();String[] values={"Персонажи","Портреты","Фэнтези","Чиби","Фоны","Другое"};setSpinner(categories,values);content.addView(categories);
  TextView hint=message();hint.setText("JPEG, PNG или WebP. Максимальный размер — 10 МБ. Работа будет опубликована для клиентов.");content.addView(hint);
  Button choose=button("Выбрать изображение и опубликовать");content.addView(choose);
  choose.setOnClickListener(v->{String t=title.getText().toString().trim(),d=description.getText().toString().trim();if(t.isEmpty()){toast("Укажи название работы.");return;}if(t.length()>120||d.length()>1000){toast("Название или описание слишком длинное.");return;}
   pendingGalleryTitle=t;pendingGalleryDescription=d;pendingGalleryCategory=values[categories.getSelectedItemPosition()];Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("image/*");startActivityForResult(intent,4103);});
  Button back=button("← Назад в галерею");content.addView(back);back.setOnClickListener(v->loadGallery());
 }
 private void previewArtwork(JSONArray works,int startIndex){
  showArtworkDetail(works,startIndex);
 }
 private void showArtworkDetail(JSONArray works,int index){
  if(index<0||index>=works.length())return;
  JSONObject work=works.optJSONObject(index);if(work==null)return;
  long id=work.optLong("id");String title=work.optString("title","Без названия");
  LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);layout.setPadding(dp(12),dp(8),dp(12),dp(8));
  ImageView image=new ImageView(this);image.setAdjustViewBounds(true);image.setMaxHeight(dp(440));image.setScaleType(ImageView.ScaleType.FIT_CENTER);layout.addView(image,new LinearLayout.LayoutParams(-1,-2));
  TextView info=label("",14,false);layout.addView(info);
  TextView loading=label("Загружаем изображение…",13,false);layout.addView(loading);
  LinearLayout navigation=new LinearLayout(this);navigation.setOrientation(LinearLayout.HORIZONTAL);
  Button previous=button("← Назад"),next=button("Далее →");navigation.addView(previous,new LinearLayout.LayoutParams(0,-2,1));navigation.addView(next,new LinearLayout.LayoutParams(0,-2,1));layout.addView(navigation);
  previous.setEnabled(index>0);next.setEnabled(index<works.length()-1);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setView(layout).setNegativeButton("Закрыть",null).create();
  previous.setOnClickListener(v->{dialog.dismiss();showArtworkDetail(works,index-1);});
  next.setOnClickListener(v->{dialog.dismiss();showArtworkDetail(works,index+1);});
  String description=work.optString("description","");String category=work.optString("category","");
  StringBuilder details=new StringBuilder();if(!category.isEmpty())details.append("Категория: ").append(category);
  if(!description.isEmpty()){if(details.length()>0)details.append("\n");details.append(description);}
  if(work.optBoolean("featured",false)){if(details.length()>0)details.append("\n");details.append("★ Избранная работа");}
  if(!"ARTIST".equals(userRole)){if(details.length()>0)details.append("\n");details.append("Художник: ").append(work.optString("artistName",""));}
  details.append("\nРабота ").append(index+1).append(" из ").append(works.length());
  info.setText(details.toString());dialog.show();
  executor.execute(()->{try{byte[] bytes=Api.download(apiUrl,"/api/gallery/"+id+"/file",accessToken);android.graphics.Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
   runOnUiThread(()->{if(!dialog.isShowing())return;loading.setVisibility(View.GONE);if(bitmap==null){loading.setVisibility(View.VISIBLE);loading.setText("Не удалось открыть изображение.");return;}image.setImageBitmap(bitmap);});}
   catch(Exception ex){runOnUiThread(()->{if(dialog.isShowing()){loading.setText(friendlyError(ex));}});}});
 }
 private void setArtworkVisibility(JSONObject work,boolean visible){
  JSONObject body=new JSONObject();try{body.put("publicVisible",visible);body.put("featured",work.optBoolean("featured",false));body.put("displayOrder",work.optInt("displayOrder",0));body.put("category",work.isNull("category")?"":work.optString("category",""));}catch(Exception ex){toast("Не удалось подготовить изменения.");return;}
  executor.execute(()->{try{Api.request(apiUrl,"PATCH","/api/gallery/"+work.optLong("id")+"/presentation",body,accessToken);runOnUiThread(()->{toast(visible?"Работа опубликована":"Работа скрыта от клиентов");loadGallery();});}catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}});
 }
 private void deleteArtwork(long id){executor.execute(()->{try{Api.delete(apiUrl,"/api/gallery/"+id,accessToken);runOnUiThread(()->{toast("Работа удалена из галереи.");loadGallery();});}catch(Exception ex){runOnUiThread(()->toast(friendlyError(ex)));}});}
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

  static byte[] download(String base,String path,String token)throws Exception{
   java.net.HttpURLConnection c=null;try{c=open(base,"GET",path,token);int status=c.getResponseCode();if(status<200||status>=300)throw new IOException("Не удалось загрузить файл: HTTP "+status);try(java.io.InputStream in=c.getInputStream();java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toByteArray();}}
   finally{if(c!=null)c.disconnect();}
  }
  static JSONObject upload(String base,String path,byte[] bytes,String filename,String mime,String token)throws Exception{return upload(base,path,bytes,filename,mime,token,new JSONObject());}
  static JSONObject upload(String base,String path,byte[] bytes,String filename,String mime,String token,JSONObject fields)throws Exception{
   String boundary="ArtManagerBoundary"+System.currentTimeMillis();java.net.HttpURLConnection c=null;
   try{c=open(base,"POST",path,token);c.setDoOutput(true);c.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
    try(java.io.OutputStream out=c.getOutputStream()){java.util.Iterator<String> it=fields.keys();while(it.hasNext()){String key=it.next();String value=fields.optString(key,"");out.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\""+key+"\"\r\n\r\n"+value+"\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));}
     out.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+filename+"\"\r\nContent-Type: "+mime+"\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));out.write(bytes);out.write(("\r\n--"+boundary+"--\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));}
    return new JSONObject(read(c));
   }finally{if(c!=null)c.disconnect();}
  }
  static void delete(String base,String path,String token)throws Exception{java.net.HttpURLConnection c=null;try{c=open(base,"DELETE",path,token);read(c);}finally{if(c!=null)c.disconnect();}}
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
