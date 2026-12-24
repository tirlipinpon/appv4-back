package com.appv4.ai.application;

/**
 * Le modèle Control Center déjà choisi pour un besoin.
 *
 * <p><b>Business :</b> sans modèle choisi, l'appel ne part pas. Le réglage local déjà gardé n'est pas effacé.
 * <p><b>Technique :</b> {@code configured} vient de la lecture Control Center, pas d'un choix local.
 */
public record LienBesoin(String code, String modelId, String provider, String model, boolean configured) {
}
