package com.artmanager.server.order;
import com.artmanager.server.user.AppUser;
import com.artmanager.server.user.UserRepository;
import com.artmanager.server.user.UserRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController @RequestMapping("/api/prices")
public class PriceController {
 private final PriceItemRepository prices;private final UserRepository users;
 public PriceController(PriceItemRepository prices,UserRepository users){this.prices=prices;this.users=users;}
 public record PriceRequest(@NotBlank @Size(max=120) String title,@NotNull OrderType orderType,@NotNull BackgroundType backgroundType,@NotNull @DecimalMin("0.01") @Digits(integer=8,fraction=2) BigDecimal price,@Size(max=500) String description,@Min(1) @Max(90) Integer discountPercent,LocalDate discountStartsAt,LocalDate discountEndsAt){}
 public record PriceResponse(Long id,Long artistId,String title,OrderType orderType,BackgroundType backgroundType,BigDecimal price,BigDecimal effectivePrice,String description,boolean active,Integer discountPercent,LocalDate discountStartsAt,LocalDate discountEndsAt,boolean discountActive){
  static PriceResponse from(PriceItem p){return new PriceResponse(p.getId(),p.getArtist()==null?null:p.getArtist().getId(),p.getTitle(),p.getOrderType(),p.getBackgroundType(),p.getPrice(),p.getEffectivePrice(),p.getDescription(),p.isActive(),p.getDiscountPercent(),p.getDiscountStartsAt(),p.getDiscountEndsAt(),p.isDiscountActive());}}
 @GetMapping public List<PriceResponse> list(Authentication auth){AppUser artist=requireArtist(auth);return prices.findAllByArtist_IdAndActiveTrueOrderByCreatedAtDesc(artist.getId()).stream().map(PriceResponse::from).toList();}
 @PostMapping @ResponseStatus(HttpStatus.CREATED) public PriceResponse create(@Valid @RequestBody PriceRequest r,Authentication auth){AppUser artist=requireArtist(auth);validateDates(r);return PriceResponse.from(prices.save(new PriceItem(artist,r.title().trim(),r.orderType(),r.backgroundType(),r.price(),clean(r.description()),r.discountPercent(),r.discountStartsAt(),r.discountEndsAt())));}
 @PutMapping("/{id}") public PriceResponse update(@PathVariable Long id,@Valid @RequestBody PriceRequest r,Authentication auth){AppUser artist=requireArtist(auth);validateDates(r);PriceItem p=prices.findByIdAndArtist_IdAndActiveTrue(id,artist.getId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));p.update(r.title().trim(),r.orderType(),r.backgroundType(),r.price(),clean(r.description()),r.discountPercent(),r.discountStartsAt(),r.discountEndsAt());return PriceResponse.from(prices.save(p));}
 @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deactivate(@PathVariable Long id,Authentication auth){AppUser artist=requireArtist(auth);PriceItem p=prices.findByIdAndArtist_IdAndActiveTrue(id,artist.getId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));p.deactivate();prices.save(p);}
 private void validateDates(PriceRequest r){if(r.discountPercent()==null&&(r.discountStartsAt()!=null||r.discountEndsAt()!=null))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Discount dates require a discount percentage.");if(r.discountStartsAt()!=null&&r.discountEndsAt()!=null&&r.discountEndsAt().isBefore(r.discountStartsAt()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Discount end date must not be before start date.");}
 private AppUser currentUser(Authentication a){return users.findByEmailIgnoreCase(a.getName()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));}
 private AppUser requireArtist(Authentication a){AppUser u=currentUser(a);if(u.getRole()!=UserRole.ARTIST)throw new AccessDeniedException("Only artists can manage the price list.");return u;}
 private String clean(String s){return s==null||s.isBlank()?null:s.trim();}
}