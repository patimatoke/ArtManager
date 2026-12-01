package com.artmanager.desktop;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
public class ApiClient {
 public static final String API_URL=System.getProperty("artmanager.api","http://localhost:8080");
 private final HttpClient client=HttpClient.newHttpClient();
 public String post(String path,String json)throws Exception{
  HttpRequest req=HttpRequest.newBuilder(URI.create(API_URL+path)).header("Content-Type","application/json")
   .POST(HttpRequest.BodyPublishers.ofString(json,StandardCharsets.UTF_8)).build();
  HttpResponse<String> res=client.send(req,HttpResponse.BodyHandlers.ofString());
  if(res.statusCode()>=400) throw new IllegalStateException(res.body());
  return res.body();
 }
}
