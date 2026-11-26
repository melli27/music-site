package com.meli.music_site.freqblog;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FreqblogCacheRepository extends JpaRepository<FreqblogCacheEntry, String> {
}
