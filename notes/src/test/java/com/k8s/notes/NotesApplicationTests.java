package com.k8s.notes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.k8s.notes.dto.NoteRequest;
import com.k8s.notes.dto.NoteResponse;
import com.k8s.notes.exception.NoteNotFoundException;
import com.k8s.notes.model.Note;
import com.k8s.notes.repository.NoteRepository;
import com.k8s.notes.service.NoteService;
import com.k8s.notes.web.NotesHttpConfig;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

class NotesApplicationTests {

	@ExtendWith(MockitoExtension.class)
	static class NoteServiceUnitTests {

		@Mock
		NoteRepository repository;

		@InjectMocks
		NoteService service;

		@Test
		void createsAndReadsNote() {
			Note persisted = new Note("Deploy on K8s", "Apply manifests");
			persisted.setId(42L);
			persisted.setCreatedAt(Instant.parse("2026-12-17T12:00:00Z"));
			persisted.setUpdatedAt(Instant.parse("2026-12-17T12:00:00Z"));

			when(repository.save(any(Note.class))).thenReturn(persisted);
			when(repository.findById(42L)).thenReturn(Optional.of(persisted));

			NoteResponse created = service.createNote(new NoteRequest("Deploy on K8s", "Apply manifests"));
			assertThat(created.id()).isEqualTo(42L);
			assertThat(service.findNote(42L).title()).isEqualTo("Deploy on K8s");
		}

		@Test
		void rejectsBlankTitleAndMissingId() {
			assertThatThrownBy(() -> service.createNote(new NoteRequest("   ", "body")))
					.isInstanceOf(IllegalArgumentException.class);

			when(repository.existsById(99L)).thenReturn(false);
			assertThatThrownBy(() -> service.removeNote(99L))
					.isInstanceOf(NoteNotFoundException.class);
		}

		@Test
		void deletesExistingNote() {
			when(repository.existsById(7L)).thenReturn(true);
			service.removeNote(7L);
			verify(repository).deleteById(7L);
		}
	}

	@WebMvcTest(NotesHttpConfig.class)
	static class NotesHttpEndpointTests {

		@Autowired
		MockMvcTester mvc;

		@MockitoBean
		NoteService noteService;

		@Test
		void supportsCrudRoutes() {
			Instant ts = Instant.parse("2026-12-17T12:00:00Z");
			NoteResponse sample = new NoteResponse(1L, "K8s YAML", "StatefulSet + Service", ts, ts);
			when(noteService.listNotes()).thenReturn(List.of(sample));
			when(noteService.createNote(any(NoteRequest.class))).thenReturn(sample);
			when(noteService.findNote(999L)).thenThrow(new NoteNotFoundException(999L));

			assertThat(mvc.get().uri("/api/notes"))
					.hasStatusOk()
					.bodyJson()
					.extractingPath("$[0].title")
					.isEqualTo("K8s YAML");

			assertThat(mvc.post().uri("/api/notes")
					.contentType(MediaType.APPLICATION_JSON)
					.content("{\"title\":\"K8s YAML\",\"content\":\"StatefulSet + Service\"}"))
					.hasStatus(201);

			assertThat(mvc.get().uri("/api/notes/999"))
					.hasStatus(404);
		}
	}
}
