package com.k8s.notes.exception;

public class NoteNotFoundException extends RuntimeException {

	private final Long noteId;

	public NoteNotFoundException(Long noteId) {
		super("Could not locate note #" + noteId + " in k8s-notes store");
		this.noteId = noteId;
	}

	public Long getNoteId() {
		return noteId;
	}
}
