package com.artmanager.server.faq;

import com.artmanager.server.user.AppUser;
import com.artmanager.server.user.UserRepository;
import com.artmanager.server.user.UserRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/faq")
public class FaqController {
    private final FaqItemRepository faq;
    private final UserRepository users;

    public FaqController(FaqItemRepository faq, UserRepository users) {
        this.faq = faq; this.users = users;
    }

    public record FaqRequest(@NotBlank @Size(max = 180) String question,
        @NotBlank @Size(max = 5000) String answer,
        @NotBlank @Size(max = 40) String category,
        @NotNull Integer sortOrder, @NotNull Boolean active) {}
    public record FaqResponse(Long id, Long artistId, String question, String answer,
        String category, Integer sortOrder, boolean active) {
        static FaqResponse from(FaqItem item) {
            return new FaqResponse(item.getId(), item.getArtist().getId(), item.getQuestion(),
                item.getAnswer(), item.getCategory(), item.getSortOrder(), item.isActive());
        }
    }

    @GetMapping
    public List<FaqResponse> list(@RequestParam(required = false) Long artistId, Authentication auth) {
        AppUser viewer = currentUser(auth);
        Long ownerId = artistId;
        if (ownerId == null) {
            if (viewer.getRole() != UserRole.ARTIST)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "artistId is required.");
            ownerId = viewer.getId();
        }
        AppUser owner = users.findById(ownerId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Artist not found."));
        if (owner.getRole() != UserRole.ARTIST)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "FAQ owner must be an artist.");
        List<FaqItem> items = viewer.getRole() == UserRole.ARTIST && viewer.getId().equals(ownerId)
            ? faq.findAllByArtist_IdOrderBySortOrderAscIdAsc(ownerId)
            : faq.findAllByArtist_IdAndActiveTrueOrderBySortOrderAscIdAsc(ownerId);
        return items.stream().map(FaqResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FaqResponse create(@Valid @RequestBody FaqRequest request, Authentication auth) {
        AppUser artist = requireArtist(auth);
        FaqItem item = new FaqItem(artist, request.question().trim(), request.answer().trim(),
            request.category().trim(), request.sortOrder(), request.active());
        return FaqResponse.from(faq.save(item));
    }

    @PutMapping("/{id}")
    public FaqResponse update(@PathVariable Long id, @Valid @RequestBody FaqRequest request, Authentication auth) {
        AppUser artist = requireArtist(auth);
        FaqItem item = ownedItem(id, artist);
        item.setQuestion(request.question().trim());
        item.setAnswer(request.answer().trim());
        item.setCategory(request.category().trim());
        item.setSortOrder(request.sortOrder());
        item.setActive(request.active());
        return FaqResponse.from(faq.save(item));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, Authentication auth) {
        AppUser artist = requireArtist(auth);
        faq.delete(ownedItem(id, artist));
    }

    private AppUser currentUser(Authentication auth) {
        return users.findByEmailIgnoreCase(auth.getName())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }
    private AppUser requireArtist(Authentication auth) {
        AppUser user = currentUser(auth);
        if (user.getRole() != UserRole.ARTIST) throw new AccessDeniedException("Only artists can manage FAQ.");
        return user;
    }
    private FaqItem ownedItem(Long id, AppUser artist) {
        FaqItem item = faq.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "FAQ item not found."));
        if (!item.getArtist().getId().equals(artist.getId()))
            throw new AccessDeniedException("You can only manage your own FAQ.");
        return item;
    }
}
