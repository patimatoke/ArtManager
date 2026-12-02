package com.artmanager.server.order;
import com.artmanager.server.user.AppUser;
import com.artmanager.server.user.UserRepository;
import com.artmanager.server.user.UserRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController @RequestMapping("/api/coupons")
public class PromoCodeController {
 private final PromoCodeRepository coupons; private final UserRepository users;
 public PromoCodeController(PromoCodeRepository coupons,UserRepository users){this.coupons=coupons;this.users=users;}
 public record CouponRequest(@NotBlank @Pattern(regexp="^[A-Za-z0-9_-]{3,32}$") String code,@NotNull @Min(1) @Max(90) Integer discountPercent,LocalDate startsAt,LocalDate endsAt,@Min(1) Integer maxUses){}
 public record CouponResponse(Long id,String code,Integer discountPercent,LocalDate startsAt,LocalDate endsAt,Integer maxUses,int usedCount,boolean active,boolean available){
  static CouponResponse from(PromoCode p){return new CouponResponse(p.getId(),p.getCode(),p.getDiscountPercent(),p.getStartsAt(),p.getEndsAt(),p.getMaxUses(),p.getUsedCount(),p.isActive(),p.isAvailable());}}
 @GetMapping public List<CouponResponse> list(Authentication auth){AppUser artist=requireArtist(auth);return coupons.findAllByArtist_IdOrderByCreatedAtDesc(artist.getId()).stream().map(CouponResponse::from).toList();}
 @PostMapping @ResponseStatus(HttpStatus.CREATED) public CouponResponse create(@Valid @RequestBody CouponRequest r,Authentication auth){AppUser artist=requireArtist(auth);validate(r);String code=PromoCode.normalize(r.code());if(coupons.findByArtist_IdAndCodeIgnoreCase(artist.getId(),code).isPresent())throw new ResponseStatusException(HttpStatus.CONFLICT,"Такой промокод уже существует.");return CouponResponse.from(coupons.save(new PromoCode(artist,code,r.discountPercent(),r.startsAt(),r.endsAt(),r.maxUses())));}
 @PutMapping("/{id}") public CouponResponse update(@PathVariable Long id,@Valid @RequestBody CouponRequest r,Authentication auth){AppUser artist=requireArtist(auth);validate(r);PromoCode p=coupons.findByIdAndArtist_Id(id,artist.getId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));String code=PromoCode.normalize(r.code());coupons.findByArtist_IdAndCodeIgnoreCase(artist.getId(),code).filter(other->!other.getId().equals(id)).ifPresent(other->{throw new ResponseStatusException(HttpStatus.CONFLICT,"Такой промокод уже существует.");});p.update(code,r.discountPercent(),r.startsAt(),r.endsAt(),r.maxUses());return CouponResponse.from(coupons.save(p));}
 @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deactivate(@PathVariable Long id,Authentication auth){AppUser artist=requireArtist(auth);PromoCode p=coupons.findByIdAndArtist_Id(id,artist.getId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));p.deactivate();coupons.save(p);}
 private void validate(CouponRequest r){if(r.startsAt()!=null&&r.endsAt()!=null&&r.endsAt().isBefore(r.startsAt()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Дата окончания не может быть раньше начала.");}
 private AppUser requireArtist(Authentication auth){AppUser u=users.findByEmailIgnoreCase(auth.getName()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));if(u.getRole()!=UserRole.ARTIST)throw new AccessDeniedException("Only artists can manage promo codes.");return u;}
}