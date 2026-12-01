package com.artmanager.server.favorite;

import com.artmanager.server.gallery.GalleryArtwork;
import com.artmanager.server.gallery.GalleryArtworkRepository;
import com.artmanager.server.review.ArtistReview;
import com.artmanager.server.review.ArtistReviewRepository;
import com.artmanager.server.user.AppUser;
import com.artmanager.server.user.UserRepository;
import com.artmanager.server.user.UserRole;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/favorites")
public class FavoriteController {
    private final ArtistFavoriteRepository artistFavorites;
    private final ArtworkFavoriteRepository artworkFavorites;
    private final UserRepository users;
    private final GalleryArtworkRepository artworks;
    private final ArtistReviewRepository reviews;

    public FavoriteController(ArtistFavoriteRepository artistFavorites, ArtworkFavoriteRepository artworkFavorites,
            UserRepository users, GalleryArtworkRepository artworks, ArtistReviewRepository reviews) {
        this.artistFavorites = artistFavorites;
        this.artworkFavorites = artworkFavorites;
        this.users = users;
        this.artworks = artworks;
        this.reviews = reviews;
    }

    public record ArtistFavoriteView(Long id, String displayName, String bio, boolean avatarAvailable,
            double averageRating, long reviewCount, String specialization, String tagline, String accentColor,
            Instant savedAt) {}
    public record ArtworkFavoriteView(Long id, Long artworkId, String title, String description, String filename,
            String contentType, Long artistId, String artistName, String category, Instant savedAt) {}

    @GetMapping("/artists")
    public List<ArtistFavoriteView> artists(Authentication auth) {
        AppUser client = client(auth);
        return artistFavorites.findAllByClient_IdOrderByCreatedAtDesc(client.getId()).stream().map(f -> {
            AppUser artist = f.getArtist();
            List<ArtistReview> rows = reviews.findAllByArtist_IdOrderByCreatedAtDesc(artist.getId());
            double average = rows.stream().mapToInt(ArtistReview::getRating).average().orElse(0.0);
            return new ArtistFavoriteView(artist.getId(), artist.getDisplayName(), artist.getBio(),
                artist.getAvatarStoredFilename() != null, average, rows.size(), artist.getSpecialization(),
                artist.getTagline(), artist.getAccentColor(), f.getCreatedAt());
        }).toList();
    }

    @PostMapping("/artists/{artistId}")
    @ResponseStatus(HttpStatus.CREATED)
    public ArtistFavoriteView addArtist(@PathVariable Long artistId, Authentication auth) {
        AppUser client = client(auth);
        AppUser artist = users.findById(artistId).filter(u -> u.getRole() == UserRole.ARTIST)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Artist not found."));
        if (client.getId().equals(artist.getId()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot favorite your own artist account.");
        ArtistFavorite favorite = artistFavorites.findByClient_IdAndArtist_Id(client.getId(), artistId)
            .orElseGet(() -> artistFavorites.save(new ArtistFavorite(client, artist)));
        List<ArtistReview> rows = reviews.findAllByArtist_IdOrderByCreatedAtDesc(artistId);
        return new ArtistFavoriteView(artist.getId(), artist.getDisplayName(), artist.getBio(),
            artist.getAvatarStoredFilename() != null, rows.stream().mapToInt(ArtistReview::getRating).average().orElse(0.0),
            rows.size(), artist.getSpecialization(), artist.getTagline(), artist.getAccentColor(), favorite.getCreatedAt());
    }

    @DeleteMapping("/artists/{artistId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeArtist(@PathVariable Long artistId, Authentication auth) {
        AppUser client = client(auth);
        artistFavorites.findByClient_IdAndArtist_Id(client.getId(), artistId).ifPresent(artistFavorites::delete);
    }

    @GetMapping("/artworks")
    public List<ArtworkFavoriteView> artworks(Authentication auth) {
        AppUser client = client(auth);
        return artworkFavorites.findAllByClient_IdOrderByCreatedAtDesc(client.getId()).stream()
            .filter(f -> f.getArtwork().isPublicVisible()).map(f -> artworkView(f.getArtwork(), f.getCreatedAt())).toList();
    }

    @PostMapping("/artworks/{artworkId}")
    @ResponseStatus(HttpStatus.CREATED)
    public ArtworkFavoriteView addArtwork(@PathVariable Long artworkId, Authentication auth) {
        AppUser client = client(auth);
        GalleryArtwork artwork = artworks.findById(artworkId)
            .filter(GalleryArtwork::isPublicVisible)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Public artwork not found."));
        ArtworkFavorite favorite = artworkFavorites.findByClient_IdAndArtwork_Id(client.getId(), artworkId)
            .orElseGet(() -> artworkFavorites.save(new ArtworkFavorite(client, artwork)));
        return artworkView(artwork, favorite.getCreatedAt());
    }

    @DeleteMapping("/artworks/{artworkId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeArtwork(@PathVariable Long artworkId, Authentication auth) {
        AppUser client = client(auth);
        artworkFavorites.findByClient_IdAndArtwork_Id(client.getId(), artworkId).ifPresent(artworkFavorites::delete);
    }

    private ArtworkFavoriteView artworkView(GalleryArtwork artwork, Instant savedAt) {
        return new ArtworkFavoriteView(artwork.getId(), artwork.getId(), artwork.getTitle(), artwork.getDescription(),
            artwork.getOriginalFilename(), artwork.getContentType(), artwork.getArtist().getId(),
            artwork.getArtist().getDisplayName(), artwork.getCategory(), savedAt);
    }

    private AppUser client(Authentication auth) {
        AppUser user = users.findByEmailIgnoreCase(auth.getName())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (user.getRole() != UserRole.CLIENT)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only clients can use favorites.");
        return user;
    }
}
