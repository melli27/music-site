package com.meli.moodify.profile;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MusicProfileRepository extends JpaRepository<MusicProfileEntry, String> {
}
