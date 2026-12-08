package com.pm.urlshortner.repository;

import com.pm.urlshortner.model.ShortUrl;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ShortUrlRepository extends JpaRepository<ShortUrl, Long> {

    Optional<ShortUrl> findByShortCode(String shortCode);

    @Query(value = "SELECT nextval('url_code_seq')", nativeQuery = true)
    Long getNextCodeSequence();
}
