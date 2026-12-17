package com.k8s.notes.web;

import com.k8s.notes.dto.NoteRequest;
import com.k8s.notes.dto.NoteResponse;
import com.k8s.notes.exception.NoteNotFoundException;
import com.k8s.notes.service.NoteService;
import java.net.URI;
import java.time.Instant;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;

@Configuration
public class NotesHttpConfig {

	@Bean
	RouterFunction<ServerResponse> k8sNotesRoutes(NoteService noteOps) {
		return RouterFunctions.route()
				.path("/api/notes", builder -> builder
						.GET("", req -> ServerResponse.ok()
								.contentType(MediaType.APPLICATION_JSON)
								.body(noteOps.listNotes()))
						.POST("", req -> {
							NoteRequest payload = req.body(NoteRequest.class);
							NoteResponse saved = noteOps.createNote(payload);
							URI location = req.uriBuilder().path("/{id}").build(saved.id());
							return ServerResponse.created(location)
									.contentType(MediaType.APPLICATION_JSON)
									.body(saved);
						})
						.GET("/{noteId}", req -> {
							Long id = parseId(req);
							return ServerResponse.ok()
									.contentType(MediaType.APPLICATION_JSON)
									.body(noteOps.findNote(id));
						})
						.PUT("/{noteId}", req -> {
							Long id = parseId(req);
							NoteRequest payload = req.body(NoteRequest.class);
							return ServerResponse.ok()
									.contentType(MediaType.APPLICATION_JSON)
									.body(noteOps.updateNote(id, payload));
						})
						.DELETE("/{noteId}", req -> {
							Long id = parseId(req);
							noteOps.removeNote(id);
							return ServerResponse.noContent().build();
						})
				)
				.onError(NoteNotFoundException.class, (ex, req) -> {
					ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
					problem.setTitle("K8s Note Resource Missing");
					problem.setProperty("observedAt", Instant.now());
					return ServerResponse.status(HttpStatus.NOT_FOUND)
							.contentType(MediaType.APPLICATION_PROBLEM_JSON)
							.body(problem);
				})
				.onError(IllegalArgumentException.class, (ex, req) -> {
					ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
					problem.setTitle("Invalid Note Payload");
					problem.setProperty("observedAt", Instant.now());
					return ServerResponse.badRequest()
							.contentType(MediaType.APPLICATION_PROBLEM_JSON)
							.body(problem);
				})
				.build();
	}

	private static Long parseId(ServerRequest req) {
		try {
			return Long.valueOf(req.pathVariable("noteId"));
		} catch (NumberFormatException ex) {
			throw new IllegalArgumentException("Path parameter noteId must be a valid integer");
		}
	}
}
