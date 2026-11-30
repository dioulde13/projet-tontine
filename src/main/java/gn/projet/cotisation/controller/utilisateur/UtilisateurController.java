package gn.projet.cotisation.controller.utilisateur;

import gn.projet.cotisation.dto.mapper.UtilisateurMapper; // conversion Utilisateur -> UtilisateurResponseDTO
import gn.projet.cotisation.dto.mapper.VillageMapper; // conversion Village -> VillageResponseDTO
import gn.projet.cotisation.dto.utilisateurs.UpdateMonProfilRequestDTO; // DTO reçu du client pour l'auto-modification du profil
import gn.projet.cotisation.dto.utilisateurs.UpdateUtilisateurRequestDTO; // DTO reçu du client
import gn.projet.cotisation.dto.utilisateurs.UtilisateurResponseDTO; // DTO renvoyé au client
import gn.projet.cotisation.dto.villages.VillageResponseDTO;
import gn.projet.cotisation.security.CustomUserDetails; // représente l'utilisateur authentifié pour la requête en cours
import gn.projet.cotisation.service.utilisateur.UtilisateurService; // logique métier injectée
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus; // codes HTTP
import org.springframework.security.core.annotation.AuthenticationPrincipal; // injecte l'utilisateur connecté
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable; // extrait {id} depuis l'URL
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody; // JSON du corps -> objet Java
import org.springframework.web.bind.annotation.RequestMapping; // préfixe d'URL commun
import org.springframework.web.bind.annotation.ResponseStatus; // fixe le code HTTP d'une méthode
import org.springframework.web.bind.annotation.RestController; // renvoie du JSON, pas une vue HTML

import java.util.List;

// Contrôleur simplifié : plus de gestion manuelle des cas d'erreur. Le service lève
// UtilisateurNotFoundException (-> 404) ou TelephoneDejaUtiliseException (-> 409),
// GlobalExceptionHandler s'occupe de les transformer en réponse HTTP appropriée.
@RestController
@RequestMapping("/api/utilisateurs") // toutes les routes ci-dessous commencent par /api/utilisateurs
public class UtilisateurController {

    private final UtilisateurService utilisateurService; // seule dépendance du contrôleur

    // Spring injecte automatiquement UtilisateurServiceImpl ici au démarrage
    public UtilisateurController(UtilisateurService utilisateurService) {
        this.utilisateurService = utilisateurService; // référence gardée dans le champ
    }

    // GET /api/utilisateurs -> liste tous les utilisateurs
    @GetMapping
    public List<UtilisateurResponseDTO> getAll() {
        return utilisateurService.findAll(); // renvoyé tel quel en JSON (jamais le mot de passe, cf. le DTO)
    }

    // GET /api/utilisateurs/{id}
    @GetMapping("/{id}")
    public UtilisateurResponseDTO getById(@PathVariable Long id) { // {id} de l'URL converti en Long
        return utilisateurService.findById(id); // 404 auto si UtilisateurNotFoundException est levée
    }

    // GET /api/utilisateurs/moi -> SON PROPRE profil, déduit du token JWT. Remplace l'ancien usage
    // frontend consistant à appeler GET /api/utilisateurs (TOUTE la liste) puis filtrer côté client sur
    // son propre téléphone — ce qui exposait l'annuaire complet (noms, téléphones, rôles, villages de
    // tout le monde) à n'importe quel membre/président connecté juste pour charger sa propre session.
    @GetMapping("/moi")
    public UtilisateurResponseDTO monProfil(@AuthenticationPrincipal CustomUserDetails userDetails) {
        return UtilisateurMapper.toResponseDto(userDetails.getUtilisateur());
    }

    // GET /api/utilisateurs/moi/villages -> "la page intermédiaire" : les villages que gère
    // le PRESIDENT actuellement connecté (déduits du token JWT, pas d'un id dans l'URL).
    @GetMapping("/moi/villages")
    public List<VillageResponseDTO> mesVillagesGeres(@AuthenticationPrincipal CustomUserDetails userDetails) {
        // @AuthenticationPrincipal : Spring Security remplit ce paramètre avec l'objet posé dans
        // SecurityContextHolder par JwtAuthenticationFilter pour CETTE requête — donc déjà l'utilisateur
        // authentifié, rechargé frais depuis la base (villagesGeres à jour, pas besoin de re-requêter ici).
        return userDetails.getUtilisateur().getVillagesGeres().stream()
                .map(VillageMapper::toResponseDto)
                .toList();
    }

    // PUT /api/utilisateurs/moi -> modifie SON PROPRE profil (nom/prenom/telephone/mot de passe),
    // jamais celui d'un autre id de l'URL : l'identité vient exclusivement du token JWT, exactement
    // comme GET /api/utilisateurs/moi/villages ci-dessus.
    @PutMapping("/moi")
    public UtilisateurResponseDTO updateMonProfil(
            @Valid @RequestBody UpdateMonProfilRequestDTO dto,
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        return utilisateurService.updateMonProfil(userDetails.getUtilisateur(), dto);
    }

    // POST /api/utilisateurs -> 409 automatique si le téléphone est déjà pris
    @PostMapping
    public UtilisateurResponseDTO create(@Valid @RequestBody UpdateUtilisateurRequestDTO dto) { // corps JSON -> DTO
        return utilisateurService.create(dto); // renvoie l'utilisateur créé (sans motDePasse)
    }

    // PUT /api/utilisateurs/{id} -> un ADMIN peut modifier n'importe qui ; un PRESIDENT seulement un
    // membre d'un village qu'il gère (voir UtilisateurServiceImpl.verifierPresidentGereCeMembre).
    @PutMapping("/{id}")
    public UtilisateurResponseDTO update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUtilisateurRequestDTO dto,
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        return utilisateurService.update(id, dto, userDetails.getUtilisateur());
    }

    // DELETE /api/utilisateurs/{id} -> même restriction que update() ci-dessus.
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT) // 204 : succès, rien à renvoyer
    public void delete(@PathVariable Long id, @AuthenticationPrincipal CustomUserDetails userDetails) {
        utilisateurService.delete(id, userDetails.getUtilisateur()); // succès -> 204 ; id absent -> exception -> 404
    }
}
