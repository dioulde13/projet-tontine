package gn.projet.cotisation.dto.utilisateurs;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// DTO de requête pour la modification du PROPRE profil de l'utilisateur connecté (PUT /api/utilisateurs/moi).
// Volontairement séparé de UpdateUtilisateurRequestDTO (utilisé par l'ADMIN pour gérer n'importe quel
// utilisateur) : pas de roleIds/villageId/villagesGeresIds ici, pour qu'il soit structurellement
// impossible qu'un président/membre s'auto-attribue un rôle ou un village via ce endpoint.
public record UpdateMonProfilRequestDTO(
        @NotBlank(message = "Le nom est requis")
        String nom,
        @NotBlank(message = "Le prénom est requis")
        String prenom,
        @NotBlank(message = "Le téléphone est requis")
        @Pattern(regexp = "^\\+?[0-9]{8,15}$", message = "Numéro de téléphone invalide")
        String telephone,
        // Requis uniquement si nouveauMotDePasse est renseigné, ou si le téléphone change (voir
        // UtilisateurServiceImpl.updateMonProfil : le téléphone sert aussi de mot de passe de secours,
        // le changer revient donc à changer le mot de passe).
        String motDePasseActuel,
        // null = ne pas changer le mot de passe actuel.
        @Size(min = 6, message = "Le mot de passe doit contenir au moins 6 caractères")
        String nouveauMotDePasse
) {
}
