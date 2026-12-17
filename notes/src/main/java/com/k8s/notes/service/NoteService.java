package com.k8s.notes.service;

import com.k8s.notes.dto.NoteRequest;
import com.k8s.notes.dto.NoteResponse;
import com.k8s.notes.exception.NoteNotFoundException;
import com.k8s.notes.model.Note;
import com.k8s.notes.repository.NoteRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NoteService {

	private final NoteRepository repository;

	public NoteService(NoteRepository repository) {
		this.repository = repository;
	}

	@Transactional(readOnly = true)
	public List<NoteResponse> listNotes() {
		return repository.findAllByOrderByUpdatedAtDesc()
				.stream()
				.map(NoteResponse::from)
				.toList();
	}

	@Transactional(readOnly = true)
	public NoteResponse findNote(Long id) {
		return repository.findById(id)
				.map(NoteResponse::from)
				.orElseThrow(() -> new NoteNotFoundException(id));
	}

	@Transactional
	public NoteResponse createNote(NoteRequest payload) {
		String normalizedTitle = requireNonBlankTitle(payload);
		Note entity = new Note(normalizedTitle, payload.content());
		return NoteResponse.from(repository.save(entity));
	}

	@Transactional
	public NoteResponse updateNote(Long id, NoteRequest payload) {
		String normalizedTitle = requireNonBlankTitle(payload);
		Note existing = repository.findById(id)
				.orElseThrow(() -> new NoteNotFoundException(id));
		existing.setTitle(normalizedTitle);
		existing.setContent(payload.content());
		return NoteResponse.from(repository.save(existing));
	}

	@Transactional
	public void removeNote(Long id) {
		if (!repository.existsById(id)) {
			throw new NoteNotFoundException(id);
		}
		repository.deleteById(id);
	}

	private String requireNonBlankTitle(NoteRequest payload) {
		if (payload == null || payload.title() == null || payload.title().isBlank()) {
			throw new IllegalArgumentException("Note title must not be blank");
		}
		return payload.title().trim();
	}
}
