package com.k8s.notes.repository;

import com.k8s.notes.model.Note;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NoteRepository extends JpaRepository<Note, Long> {

	List<Note> findAllByOrderByUpdatedAtDesc();
}
