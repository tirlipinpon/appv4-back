package com.appv4.ai.application;

/**
 * Un modèle du catalogue Control Center.
 *
 * <p><b>Business :</b> l'admin choisit ce modèle pour un besoin. Le nom affiché vient du catalogue.
 * <p><b>Technique :</b> {@code id} est l'identifiant Control Center. {@code modelKey} est le nom envoyé au fournisseur.
 */
public record ModeleCentre(String id, String providerKey, String modelKey, String displayName) {
}
