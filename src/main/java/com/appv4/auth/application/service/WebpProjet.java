package com.appv4.auth.application.service;

import java.util.Base64;
import java.util.Optional;

/**
 * Accepte seulement un WebP déjà assez petit pour le Projet (BACK-87).
 *
 * <p><b>Business :</b> le fichier d'origine du fournisseur n'est pas gardé.
 * <p><b>Technique :</b> magic RIFF/WEBP, 5 Mo, plus grand côté 1280.
 * <p><b>Métier / flow :</b> après {@code project-image}, avant l'insert.
 */
final class WebpProjet {

	static final int MAX_BYTES = 5 * 1024 * 1024;

	static final int MAX_SIDE = 1280;

	private WebpProjet() {
	}

	static Optional<byte[]> accepter(String brut) {
		byte[] bytes = decoder(brut);
		if (bytes.length == 0 || !estWebp(bytes) || bytes.length > MAX_BYTES) {
			return Optional.empty();
		}
		return dimensions(bytes)
				.filter(dim -> Math.max(dim[0], dim[1]) <= MAX_SIDE)
				.map(dim -> bytes);
	}

	static byte[] decoder(String brut) {
		if (brut == null || brut.isBlank()) {
			return new byte[0];
		}
		String payload = brut.trim();
		int comma = payload.indexOf(',');
		if (payload.startsWith("data:") && comma > 0) {
			payload = payload.substring(comma + 1);
		}
		try {
			return Base64.getDecoder().decode(payload.replaceAll("\\s", ""));
		} catch (IllegalArgumentException ex) {
			return new byte[0];
		}
	}

	static boolean estWebp(byte[] bytes) {
		return bytes.length >= 12
				&& bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
				&& bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
	}

	/**
	 * Largeur et hauteur si le chunk VP8 / VP8L / VP8X est lisible.
	 */
	static Optional<int[]> dimensions(byte[] bytes) {
		if (!estWebp(bytes) || bytes.length < 20) {
			return Optional.empty();
		}
		int offset = 12;
		while (offset + 8 <= bytes.length) {
			String type = new String(bytes, offset, 4);
			int size = u32(bytes, offset + 4);
			int data = offset + 8;
			if ("VP8X".equals(type) && data + 10 <= bytes.length) {
				int width = 1 + u24(bytes, data + 4);
				int height = 1 + u24(bytes, data + 7);
				return Optional.of(new int[] {width, height});
			}
			if ("VP8 ".equals(type) && data + 10 <= bytes.length) {
				int sig = bytes[data] == (byte) 0x9d ? data : data + 3;
				if (sig + 7 <= bytes.length && bytes[sig] == (byte) 0x9d) {
					int width = u16(bytes, sig + 3) & 0x3fff;
					int height = u16(bytes, sig + 5) & 0x3fff;
					return Optional.of(new int[] {width, height});
				}
			}
			if ("VP8L".equals(type) && data + 5 <= bytes.length && bytes[data] == 0x2f) {
				int bits = (bytes[data + 1] & 0xff)
						| ((bytes[data + 2] & 0xff) << 8)
						| ((bytes[data + 3] & 0xff) << 16)
						| ((bytes[data + 4] & 0xff) << 24);
				int width = (bits & 0x3fff) + 1;
				int height = ((bits >> 14) & 0x3fff) + 1;
				return Optional.of(new int[] {width, height});
			}
			offset = data + size + (size & 1);
		}
		return Optional.empty();
	}

	private static int u16(byte[] bytes, int i) {
		return (bytes[i] & 0xff) | ((bytes[i + 1] & 0xff) << 8);
	}

	private static int u24(byte[] bytes, int i) {
		return (bytes[i] & 0xff) | ((bytes[i + 1] & 0xff) << 8) | ((bytes[i + 2] & 0xff) << 16);
	}

	private static int u32(byte[] bytes, int i) {
		return (bytes[i] & 0xff)
				| ((bytes[i + 1] & 0xff) << 8)
				| ((bytes[i + 2] & 0xff) << 16)
				| ((bytes[i + 3] & 0xff) << 24);
	}
}
