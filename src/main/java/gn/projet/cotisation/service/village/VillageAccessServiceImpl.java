package gn.projet.cotisation.service.village;

import gn.projet.cotisation.entity.Utilisateur;
import gn.projet.cotisation.entity.Village;
import gn.projet.cotisation.exception.village.VillageAccessDeniedException;
import gn.projet.cotisation.exception.village.VillageNotFoundException;
import gn.projet.cotisation.repository.village.VillageRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class VillageAccessServiceImpl implements VillageAccessService {

    // Le trésorier a une vision ET des droits globaux (tous les villages, pas seulement ceux qu'on
    // lui assigne) : contrairement au président, il n'a pas de "villagesGeres" à vérifier ici.
    private static final String ROLE_TRESORIER = "TRESORIER";

    private final VillageRepository villageRepository;

    public VillageAccessServiceImpl(VillageRepository villageRepository) {
        this.villageRepository = villageRepository;
    }

    @Override
    public Village verifierEtRecupererVillageGere(Long villageId, Utilisateur president) {
        // "villageId" vient tel quel du paramètre reçu par cette méthode — remonte jusqu'à
        // UtilisateurServiceImpl.createMembre(), qui l'a lui-même reçu du contrôleur (donc de l'URL).
        // "president" vient de la même chaîne : CustomUserDetails.getUtilisateur() -> contrôleur -> service -> ici.
        log.debug("Vérification d'accès : villageId={}, president.telephone={}, president.villagesGeres.size={}",
                villageId, president.getTelephone(), president.getVillagesGeres().size());

        Village village = villageRepository.findById(villageId)
                .orElseThrow(() -> new VillageNotFoundException(villageId));

        if (aLeRole(president, ROLE_TRESORIER)) {
            // Accès global : pas de vérification d'appartenance à villagesGeres.
            return village;
        }

        // au moins un village de villagesGeres doit porter cet id
        boolean gereParCePresident = president.getVillagesGeres().stream()
                .anyMatch(v -> v.getId().equals(villageId));

        log.debug("Résultat : village={} (id={}), géré par ce président ? {}",
                village.getNom(), village.getId(), gereParCePresident);

        if (!gereParCePresident) {
            // On a déjà chargé "village" juste au-dessus : on réutilise son nom directement,
            // pas besoin d'une requête supplémentaire.
            throw new VillageAccessDeniedException(village.getNom());
        }

        return village;
    }

    private boolean aLeRole(Utilisateur utilisateur, String nomRole) {
        return utilisateur.getRoles().stream().anyMatch(r -> r.getNom().equals(nomRole));
    }
}
