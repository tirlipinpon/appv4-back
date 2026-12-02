package com.appv4.auth.infrastructure.adapter.out.persistence;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.appv4.auth.application.port.out.ProjetSessionPort.Session;

/**
 * Projet d'un enfant (BACK-70, BACK-85).
 *
 * <p><b>Business :</b> un seul ouvert à la fois. Le fil garde l'étape en cours.
 * <p><b>Technique :</b> table {@code back_child_projects}.
 */
@Entity
@Table(name = "back_child_projects")
public class BackChildProjectEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "child_id", nullable = false)
	private long childId;

	@Column(nullable = false, length = 16)
	private String state;

	@Column(nullable = false, length = 16)
	private String step = "idee";

	@Column(nullable = false, columnDefinition = "text")
	private String idea = "";

	@Column(nullable = false, columnDefinition = "text")
	private String understood = "";

	@Column(nullable = false, columnDefinition = "text")
	private String question = "";

	@Column(nullable = false, length = 16)
	private String attendu = "libre";

	@Column(nullable = false, columnDefinition = "text")
	private String options = "";

	@Column(nullable = false, columnDefinition = "text")
	private String choices = "";

	@Column(nullable = false)
	private boolean autre;

	@Column(name = "last_answer", nullable = false, columnDefinition = "text")
	private String lastAnswer = "";

	@Column(name = "held_step", nullable = false, length = 16)
	private String heldStep = "";

	@Column(name = "held_question", nullable = false, columnDefinition = "text")
	private String heldQuestion = "";

	@Column(name = "held_attendu", nullable = false, length = 16)
	private String heldAttendu = "";

	@Column(name = "held_options", nullable = false, columnDefinition = "text")
	private String heldOptions = "";

	@Column(name = "held_autre", nullable = false)
	private boolean heldAutre;

	@Column(name = "no_progress", nullable = false)
	private int noProgress;

	@Column(name = "verif_repeats", nullable = false)
	private int verifRepeats;

	@Column(name = "choix_repeats", nullable = false)
	private int choixRepeats;

	@Column(name = "resume_repeats", nullable = false)
	private int resumeRepeats;

	@Column(name = "pack_idea", nullable = false, columnDefinition = "text")
	private String packIdea = "";

	@Column(name = "pack_choices", nullable = false, columnDefinition = "text")
	private String packChoices = "";

	@Column(name = "pack_resume", nullable = false, columnDefinition = "text")
	private String packResume = "";

	@Column(name = "pack_image", nullable = false)
	private boolean packImage;

	@Column(name = "pack_proposition", nullable = false, columnDefinition = "text")
	private String packProposition = "";

	@Column(name = "stop_phrase", nullable = false, columnDefinition = "text")
	private String stopPhrase = "";

	@Column(nullable = false)
	private boolean validated;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt = Instant.now();

	protected BackChildProjectEntity() {
	}

	static BackChildProjectEntity open(long childId, String question) {
		BackChildProjectEntity entity = new BackChildProjectEntity();
		entity.childId = childId;
		entity.state = "ouvert";
		entity.step = "idee";
		entity.question = question;
		entity.attendu = "libre";
		return entity;
	}

	Session toSession() {
		Session session = new Session(id, childId, state, step, question, attendu);
		session.idea(idea);
		session.understood(understood);
		session.options(split(options));
		session.choices(split(choices));
		session.autre(autre);
		session.lastAnswer(lastAnswer);
		session.heldStep(heldStep);
		session.heldQuestion(heldQuestion);
		session.heldAttendu(heldAttendu);
		session.heldOptions(split(heldOptions));
		session.heldAutre(heldAutre);
		session.noProgress(noProgress);
		session.verifRepeats(verifRepeats);
		session.choixRepeats(choixRepeats);
		session.resumeRepeats(resumeRepeats);
		session.packIdea(packIdea);
		session.packChoices(split(packChoices));
		session.packResume(packResume);
		session.packImage(packImage);
		session.packProposition(packProposition);
		session.stopPhrase(stopPhrase);
		session.validated(validated);
		session.createdAt(createdAt);
		return session;
	}

	void copy(Session session) {
		this.state = session.state();
		this.step = session.step();
		this.idea = session.idea();
		this.understood = session.understood();
		this.question = session.question();
		this.attendu = session.attendu();
		this.options = String.join("\n", session.options());
		this.choices = String.join("\n", session.choices());
		this.autre = session.autre();
		this.lastAnswer = session.lastAnswer();
		this.heldStep = session.heldStep();
		this.heldQuestion = session.heldQuestion();
		this.heldAttendu = session.heldAttendu();
		this.heldOptions = String.join("\n", session.heldOptions());
		this.heldAutre = session.heldAutre();
		this.noProgress = session.noProgress();
		this.verifRepeats = session.verifRepeats();
		this.choixRepeats = session.choixRepeats();
		this.resumeRepeats = session.resumeRepeats();
		this.packIdea = session.packIdea();
		this.packChoices = String.join("\n", session.packChoices());
		this.packResume = session.packResume();
		this.packImage = session.packImage();
		this.packProposition = session.packProposition();
		this.stopPhrase = session.stopPhrase();
		this.validated = session.validated();
	}

	private static List<String> split(String raw) {
		if (raw == null || raw.isBlank()) {
			return List.of();
		}
		return Arrays.stream(raw.split("\n")).filter(line -> !line.isBlank()).toList();
	}
}
