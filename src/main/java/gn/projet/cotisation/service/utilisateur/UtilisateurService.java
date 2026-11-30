package gn.projet.cotisation.service.utilisateur; // sous-package "utilisateur" du package service

import gn.projet.cotisation.dto.utilisateurs.CreateMembreRequestDTO; // DTO reçu en entrée pour créer un membre
import gn.projet.cotisation.dto.utilisateurs.UpdateMonProfilRequestDTO; // DTO reçu en entrée pour l'auto-modification du profil
import gn.projet.cotisation.dto.utilisateurs.UpdateUtilisateurRequestDTO; // DTO reçu en entrée
import gn.projet.cotisation.dto.utilisateurs.UtilisateurResponseDTO; // DTO renvoyé en sortie
import gn.projet.cotisation.entity.Utilisateur; // entité du président connecté, passée par le contrôleur

import java.util.List;

// Interface = le CONTRAT du service Utilisateur, sans détail d'implémentation.
public interface UtilisateurService {

    List<UtilisateurResponseDTO> findAll(); // renvoie tous les utilisateurs

    UtilisateurResponseDTO findById(Long id); // lève UtilisateurNotFoundException si absent

    UtilisateurResponseDTO create(UpdateUtilisateurRequestDTO dto); // lève TelephoneDejaUtiliseException si téléphone pris

    // appelant : qui fait la requête (ADMIN ou PRESIDENT — un MEMBRE ne devrait jamais pouvoir
    // atteindre ces deux méthodes, voir SecurityConfig). Un ADMIN peut modifier/supprimer n'importe
    // qui ; un PRESIDENT seulement un membre d'un village qu'il gère (sinon UtilisateurNonGereException).
    UtilisateurResponseDTO update(Long id, UpdateUtilisateurRequestDTO dto, Utilisateur appelant); // + TelephoneDejaUtiliseException, UtilisateurNotFoundException

    void delete(Long id, Utilisateur appelant); // lève UtilisateurNotFoundException si absent, UtilisateurNonGereException si non géré

    // Crée un membre DANS un village précis, pour le compte du président actuellement connecté.
    // presidentConnecte : passé par le contrôleur (extrait du token via @AuthenticationPrincipal),
    // sert à vérifier que ce président gère bien villageId avant toute création.
    // Lève VillageNotFoundException (village inexistant), VillageAccessDeniedException (village pas géré
    // par ce président), ou TelephoneDejaUtiliseException (téléphone déjà pris).
    UtilisateurResponseDTO createMembre(Long villageId, CreateMembreRequestDTO dto, Utilisateur presidentConnecte);

    // Liste les membres d'un village précis, pour le compte du président actuellement connecté.
    // Même vérification d'accès que createMembre() : village inexistant -> VillageNotFoundException,
    // village pas géré par presidentConnecte -> VillageAccessDeniedException.
    List<UtilisateurResponseDTO> findMembresDuVIllage(Long villageId, Utilisateur presidentConnecter);

    // Modifie le PROPRE profil (nom/prenom/telephone/mot de passe) de l'utilisateur connecté — jamais
    // ses rôles ni ses villages (voir UpdateMonProfilRequestDTO). Lève TelephoneDejaUtiliseException si
    // le nouveau téléphone est pris, ou MotDePasseActuelIncorrectException si le mot de passe actuel
    // fourni ne correspond pas (requis dès que le mot de passe change, y compris via un changement de
    // téléphone qui le réinitialise automatiquement).
    UtilisateurResponseDTO updateMonProfil(Utilisateur connecte, UpdateMonProfilRequestDTO dto);

}
