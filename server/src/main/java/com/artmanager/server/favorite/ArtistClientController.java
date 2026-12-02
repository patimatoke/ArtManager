package com.artmanager.server.favorite;

import com.artmanager.server.order.CommissionOrder;
import com.artmanager.server.order.OrderRepository;
import com.artmanager.server.user.AppUser;
import com.artmanager.server.user.UserRepository;
import com.artmanager.server.user.UserRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/artist-clients")
public class ArtistClientController {
    private final ArtistClientRepository artistClients;
    private final UserRepository users;
    private final OrderRepository orders;
    public ArtistClientController(ArtistClientRepository artistClients, UserRepository users, OrderRepository orders) {
        this.artistClients=artistClients; this.users=users; this.orders=orders;
    }
    public record ClientRequest(@NotNull Long clientId, @NotNull @Min(0) @Max(90) Integer discountPercent,
                                LocalDate startsAt, LocalDate endsAt) {}
    public record ClientView(Long id, Long clientId, String displayName, String email, Integer discountPercent,
                             LocalDate startsAt, LocalDate endsAt, boolean active, boolean discountAvailable,
                             Instant addedAt) {}
    public record EligibleClient(Long id, String displayName, String email, long orderCount, boolean alreadyAdded) {}

    @GetMapping
    public List<ClientView> list(Authentication auth) {
        AppUser artist=artist(auth);
        return artistClients.findAllByArtist_IdOrderByCreatedAtDesc(artist.getId()).stream().map(this::view).toList();
    }
    @GetMapping("/eligible")
    public List<EligibleClient> eligible(Authentication auth) {
        AppUser artist=artist(auth);
        Map<Long, AppUser> clients=new LinkedHashMap<>();
        Map<Long, Long> counts=new HashMap<>();
        for(CommissionOrder order:orders.findAllByArtist_IdOrderByCreatedAtDesc(artist.getId())) {
            AppUser client=order.getClient();
            clients.putIfAbsent(client.getId(),client);
            counts.merge(client.getId(),1L,Long::sum);
        }
        Set<Long> added=new HashSet<>();
        for(ArtistClient entry:artistClients.findAllByArtist_IdOrderByCreatedAtDesc(artist.getId()))
            if(entry.isActive()) added.add(entry.getClient().getId());
        return clients.values().stream().map(c->new EligibleClient(c.getId(),c.getDisplayName(),c.getEmail(),
            counts.getOrDefault(c.getId(),0L),added.contains(c.getId()))).toList();
    }
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public ClientView add(@Valid @RequestBody ClientRequest request, Authentication auth) {
        AppUser artist=artist(auth);
        validateDates(request.startsAt(),request.endsAt());
        AppUser client=users.findById(request.clientId()).filter(u->u.getRole()==UserRole.CLIENT)
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Client not found."));
        boolean hasOrder=orders.findAllByArtist_IdOrderByCreatedAtDesc(artist.getId()).stream()
            .anyMatch(o->o.getClient().getId().equals(client.getId()));
        if(!hasOrder) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Добавить можно только клиента, который уже оформлял у вас заказ.");
        ArtistClient entry=artistClients.findByArtist_IdAndClient_Id(artist.getId(),client.getId())
            .map(existing->{existing.update(request.discountPercent(),request.startsAt(),request.endsAt());return existing;})
            .orElseGet(()->new ArtistClient(artist,client,request.discountPercent(),request.startsAt(),request.endsAt()));
        return view(artistClients.save(entry));
    }
    @PutMapping("/{id}")
    public ClientView update(@PathVariable Long id,@Valid @RequestBody ClientRequest request,Authentication auth) {
        AppUser artist=artist(auth); validateDates(request.startsAt(),request.endsAt());
        ArtistClient entry=artistClients.findByIdAndArtist_Id(id,artist.getId())
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Client not found."));
        if(!entry.getClient().getId().equals(request.clientId()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Нельзя изменить владельца записи.");
        entry.update(request.discountPercent(),request.startsAt(),request.endsAt());
        return view(artistClients.save(entry));
    }
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable Long id,Authentication auth) {
        AppUser artist=artist(auth);
        ArtistClient entry=artistClients.findByIdAndArtist_Id(id,artist.getId())
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Client not found."));
        entry.deactivate(); artistClients.save(entry);
    }
    private ClientView view(ArtistClient e) {
        return new ClientView(e.getId(),e.getClient().getId(),e.getClient().getDisplayName(),e.getClient().getEmail(),
            e.getDiscountPercent(),e.getStartsAt(),e.getEndsAt(),e.isActive(),e.isDiscountAvailable(),e.getCreatedAt());
    }
    private void validateDates(LocalDate from,LocalDate to) {
        if(from!=null&&to!=null&&to.isBefore(from))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Дата окончания должна быть не раньше начала.");
    }
    private AppUser artist(Authentication auth) {
        AppUser user=users.findByEmailIgnoreCase(auth.getName()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if(user.getRole()!=UserRole.ARTIST) throw new AccessDeniedException("Only artists can manage regular clients.");
        return user;
    }
}