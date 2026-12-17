package com.k8s.notes.exception;

import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionAdvice {

	@ExceptionHandler(NoteNotFoundException.class)
	public ProblemDetail onMissingNote(NoteNotFoundException ex) {
		ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
		detail.setTitle("K8s Note Resource Missing");
		detail.setProperty("noteId", ex.getNoteId());
		detail.setProperty("observedAt", Instant.now());
		return detail;
	}

	@ExceptionHandler(IllegalArgumentException.class)
	public ProblemDetail onInvalidInput(IllegalArgumentException ex) {
		ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
		detail.setTitle("Invalid Note Payload");
		detail.setProperty("observedAt", Instant.now());
		return detail;
	}
}
