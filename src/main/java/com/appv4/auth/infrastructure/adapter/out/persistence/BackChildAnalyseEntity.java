package com.appv4.auth.infrastructure.adapter.out.persistence;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/**
 * Cache d'une Analyse enfant / fenêtre (BACK-39).
 *
 * <p><b>Business :</b> une ligne par couple enfant et fenêtre.
 * <p><b>Technique :</b> table {@code back_child_analyses}.
 * <p><b>Métier / flow :</b> adapter out du port cache Analyse.
 */
@Entity
@Table(name = "back_child_analyses")
@IdClass(BackChildAnalyseEntity.Key.class)
public class BackChildAnalyseEntity {

	@Id
	@Column(name = "child_id", nullable = false)
	private long childId;

	@Id
	@Column(name = "window_code", nullable = false, length = 16)
	private String windowCode;

	@Column(name = "payload_json", nullable = false, columnDefinition = "TEXT")
	private String payloadJson;

	@Column(name = "watermark_instant")
	private Instant watermarkInstant;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt = Instant.now();

	protected BackChildAnalyseEntity() {
	}

	public BackChildAnalyseEntity(long childId, String windowCode, String payloadJson, Instant watermarkInstant) {
		this.childId = childId;
		this.windowCode = windowCode;
		this.payloadJson = payloadJson;
		this.watermarkInstant = watermarkInstant;
		this.updatedAt = Instant.now();
	}

	public void apply(String payloadJson, Instant watermarkInstant) {
		this.payloadJson = payloadJson;
		this.watermarkInstant = watermarkInstant;
		this.updatedAt = Instant.now();
	}

	public long getChildId() {
		return childId;
	}

	public String getWindowCode() {
		return windowCode;
	}

	public String getPayloadJson() {
		return payloadJson;
	}

	public Instant getWatermarkInstant() {
		return watermarkInstant;
	}

	public static final class Key implements java.io.Serializable {
		private long childId;
		private String windowCode;

		public Key() {
		}

		public Key(long childId, String windowCode) {
			this.childId = childId;
			this.windowCode = windowCode;
		}

		@Override
		public boolean equals(Object other) {
			if (this == other) {
				return true;
			}
			if (!(other instanceof Key key)) {
				return false;
			}
			return childId == key.childId
					&& (windowCode == null ? key.windowCode == null : windowCode.equals(key.windowCode));
		}

		@Override
		public int hashCode() {
			return Long.hashCode(childId) * 31 + (windowCode == null ? 0 : windowCode.hashCode());
		}
	}
}
