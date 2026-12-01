package com.artmanager.server.auth;
import com.artmanager.server.user.*;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/auth") @CrossOrigin(origins="*")
public class AuthController {
 private final UserRepository users;
 private final BCryptPasswordEncoder encoder=new BCryptPasswordEncoder();
 public AuthController(UserRepository users){this.users=users;}
 public record RegisterRequest(String displayName,String email,String password,UserRole role){}
 public record LoginRequest(String email,String password){}
 public record UserResponse(Long id,String displayName,String email,UserRole role){}
 @PostMapping("/register")
 public ResponseEntity<?> register(@RequestBody RegisterRequest r){
  if(r.displayName()==null||r.displayName().isBlank()||r.email()==null||
    !r.email().matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")||
    r.password()==null||r.password().length()<8||r.role()==null)
   return ResponseEntity.badRequest().body(Map.of("error","Check name, email, role and password (8+ characters)."));
  if(users.existsByEmailIgnoreCase(r.email()))
   return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error","Email already registered."));
  AppUser u=users.save(new AppUser(r.email().trim().toLowerCase(),encoder.encode(r.password()),r.role(),r.displayName().trim()));
  return ResponseEntity.status(HttpStatus.CREATED).body(new UserResponse(u.getId(),u.getDisplayName(),u.getEmail(),u.getRole()));
 }
 @PostMapping("/login")
 public ResponseEntity<?> login(@RequestBody LoginRequest r){
  if(r.email()==null||r.password()==null) return ResponseEntity.badRequest().body(Map.of("error","Email and password required."));
  return users.findByEmailIgnoreCase(r.email().trim()).filter(u->encoder.matches(r.password(),u.getPasswordHash()))
   .<ResponseEntity<?>>map(u->ResponseEntity.ok(new UserResponse(u.getId(),u.getDisplayName(),u.getEmail(),u.getRole())))
   .orElseGet(()->ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error","Invalid email or password.")));
 }
}
