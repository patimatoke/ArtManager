package com.artmanager.server.faq;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FaqItemRepository extends JpaRepository<FaqItem, Long> {
    List<FaqItem> findAllByArtist_IdAndActiveTrueOrderBySortOrderAscIdAsc(Long artistId);
    List<FaqItem> findAllByArtist_IdOrderBySortOrderAscIdAsc(Long artistId);
}
