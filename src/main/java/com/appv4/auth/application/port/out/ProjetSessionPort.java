package com.appv4.auth.application.port.out;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Projet ouvert d'un enfant, le temps du fil (BACK-85).
 *
 * <p><b>Business :</b> un seul projet ouvert. Le fil garde l'étape, pas la voix.
 * <p><b>Technique :</b> table {@code back_child_projects}.
 * <p><b>Métier / flow :</b> créer, répondre, relire. Le modèle est un autre port.
 */
public interface ProjetSessionPort {

	Optional<Session> findOpen(long childId);

	Optional<Session> findById(long projectId);

	List<Session> findClosed(long childId);

	Session create(long childId, String question);

	void save(Session session);

	final class Session {
		private long id;
		private final long childId;
		private String state;
		private String step;
		private String idea = "";
		private String understood = "";
		private String question;
		private String attendu;
		private List<String> options = new ArrayList<>();
		private List<String> choices = new ArrayList<>();
		private boolean autre;
		private String lastAnswer = "";
		private String heldStep = "";
		private String heldQuestion = "";
		private String heldAttendu = "";
		private List<String> heldOptions = new ArrayList<>();
		private boolean heldAutre;
		private int noProgress;
		private int verifRepeats;
		private int choixRepeats;
		private int resumeRepeats;
		private String packIdea = "";
		private List<String> packChoices = new ArrayList<>();
		private String packResume = "";
		private boolean packImage;
		private String packProposition = "";
		private String stopPhrase = "";
		private boolean validated;
		private Instant createdAt;

		public Session(long id, long childId, String state, String step, String question, String attendu) {
			this.id = id;
			this.childId = childId;
			this.state = state;
			this.step = step;
			this.question = question;
			this.attendu = attendu;
		}

		public long id() {
			return id;
		}

		public void id(long id) {
			this.id = id;
		}

		public long childId() {
			return childId;
		}

		public String state() {
			return state;
		}

		public void state(String state) {
			this.state = state;
		}

		public String step() {
			return step;
		}

		public void step(String step) {
			this.step = step;
		}

		public String idea() {
			return idea;
		}

		public void idea(String idea) {
			this.idea = idea;
		}

		public String understood() {
			return understood;
		}

		public void understood(String understood) {
			this.understood = understood;
		}

		public String question() {
			return question;
		}

		public void question(String question) {
			this.question = question;
		}

		public String attendu() {
			return attendu;
		}

		public void attendu(String attendu) {
			this.attendu = attendu;
		}

		public List<String> options() {
			return options;
		}

		public void options(List<String> options) {
			this.options = options;
		}

		public List<String> choices() {
			return choices;
		}

		public void choices(List<String> choices) {
			this.choices = choices;
		}

		public boolean autre() {
			return autre;
		}

		public void autre(boolean autre) {
			this.autre = autre;
		}

		public String lastAnswer() {
			return lastAnswer;
		}

		public void lastAnswer(String lastAnswer) {
			this.lastAnswer = lastAnswer;
		}

		public String heldStep() {
			return heldStep;
		}

		public void heldStep(String heldStep) {
			this.heldStep = heldStep;
		}

		public String heldQuestion() {
			return heldQuestion;
		}

		public void heldQuestion(String heldQuestion) {
			this.heldQuestion = heldQuestion;
		}

		public String heldAttendu() {
			return heldAttendu;
		}

		public void heldAttendu(String heldAttendu) {
			this.heldAttendu = heldAttendu;
		}

		public List<String> heldOptions() {
			return heldOptions;
		}

		public void heldOptions(List<String> heldOptions) {
			this.heldOptions = heldOptions;
		}

		public boolean heldAutre() {
			return heldAutre;
		}

		public void heldAutre(boolean heldAutre) {
			this.heldAutre = heldAutre;
		}

		public int noProgress() {
			return noProgress;
		}

		public void noProgress(int noProgress) {
			this.noProgress = noProgress;
		}

		public int verifRepeats() {
			return verifRepeats;
		}

		public void verifRepeats(int verifRepeats) {
			this.verifRepeats = verifRepeats;
		}

		public int choixRepeats() {
			return choixRepeats;
		}

		public void choixRepeats(int choixRepeats) {
			this.choixRepeats = choixRepeats;
		}

		public int resumeRepeats() {
			return resumeRepeats;
		}

		public void resumeRepeats(int resumeRepeats) {
			this.resumeRepeats = resumeRepeats;
		}

		public String packIdea() {
			return packIdea;
		}

		public void packIdea(String packIdea) {
			this.packIdea = packIdea;
		}

		public List<String> packChoices() {
			return packChoices;
		}

		public void packChoices(List<String> packChoices) {
			this.packChoices = packChoices;
		}

		public String packResume() {
			return packResume;
		}

		public void packResume(String packResume) {
			this.packResume = packResume;
		}

		public boolean packImage() {
			return packImage;
		}

		public void packImage(boolean packImage) {
			this.packImage = packImage;
		}

		public String packProposition() {
			return packProposition;
		}

		public void packProposition(String packProposition) {
			this.packProposition = packProposition;
		}

		public boolean hasPack() {
			return packIdea != null && !packIdea.isEmpty()
					&& packResume != null && !packResume.isEmpty()
					&& packChoices != null && !packChoices.isEmpty();
		}

		public String stopPhrase() {
			return stopPhrase;
		}

		public void stopPhrase(String stopPhrase) {
			this.stopPhrase = stopPhrase;
		}

		public boolean validated() {
			return validated;
		}

		public void validated(boolean validated) {
			this.validated = validated;
		}

		public Instant createdAt() {
			return createdAt;
		}

		public void createdAt(Instant createdAt) {
			this.createdAt = createdAt;
		}

		/**
		 * Idée à montrer au parent : celle du résumé si elle est gardée, sinon celle déjà dite.
		 */
		public String shownIdea() {
			if (packIdea != null && !packIdea.isBlank()) {
				return packIdea;
			}
			if (idea != null && !idea.isBlank()) {
				return idea;
			}
			return null;
		}
	}
}
