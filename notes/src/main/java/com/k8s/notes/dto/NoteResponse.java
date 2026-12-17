package com.k8s.notes.dto;

import com.k8s.notes.model.Note;
import java.time.Instant;

public record NoteResponse(
		Long id,
		String title,
		String content,
		Instant createdAt,
		Instant updatedAt
) {
	public static NoteResponse from(Note note) {
		return new NoteResponse(
				note.getId(),
				note.getTitle(),
				note.getContent(),
				note.getCreatedAt(),
				note.getUpdatedAt()
		);
	}
}
