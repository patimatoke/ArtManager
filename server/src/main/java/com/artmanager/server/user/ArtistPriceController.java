package com.artmanager.server.user;
import com.artmanager.server.order.PriceItem;
import com.artmanager.server.order.PriceItemRepository;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController @RequestMapping("/api/artists/{artistId}/prices")
public class ArtistPriceController {
 private final UserRepository users;private final PriceItemRepository prices;
 public ArtistPriceController(UserRepository users,PriceItemRepository prices){this.users=users;this.prices=prices;}
 public record PublicPrice(Long id,Long artistId,String title,String orderType,String backgroundType,BigDecimal price,String description,boolean active){
  static PublicPrice from(PriceItem p){return new PublicPrice(p.getId(),p.getArtist()==null?null:p.getArtist().getId(),p.getTitle(),p.getOrderType().name(),p.getBackgroundType().name(),p.getPrice(),p.getDescription(),p.isActive());}}
 @GetMapping public List<PublicPrice> list(@PathVariable Long artistId){AppUser artist=users.findById(artistId).filter(u->u.getRole()==UserRole.ARTIST).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));return prices.findAllByArtist_IdAndActiveTrueOrderByCreatedAtDesc(artist.getId()).stream().map(PublicPrice::from).toList();}
}