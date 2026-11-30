package com.meli.moodify.freqblog;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FreqblogCacheRepository extends JpaRepository<FreqblogCacheEntry, String> {
}
