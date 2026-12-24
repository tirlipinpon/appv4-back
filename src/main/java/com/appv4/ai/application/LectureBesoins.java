package com.appv4.ai.application;

import java.util.List;

import com.appv4.ai.application.port.out.RouteBesoin;

/**
 * Les besoins et les modèles qu'on peut leur brancher (BACK-32).
 *
 * <p><b>Business :</b> la liste des fournisseurs est celle des adaptateurs. Les modèles Control Center
 * viennent du catalogue, pas d'une liste locale inventée.
 */
public record LectureBesoins(
		List<RouteBesoin> besoins,
		List<String> fournisseurs,
		List<ModeleCentre> modeles,
		List<LienBesoin> liens) {

	public LectureBesoins(List<RouteBesoin> besoins, List<String> fournisseurs) {
		this(besoins, fournisseurs, List.of(), List.of());
	}
}
