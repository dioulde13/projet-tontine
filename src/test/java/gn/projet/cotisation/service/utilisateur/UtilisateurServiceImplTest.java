package gn.projet.cotisation.service.utilisateur;

import gn.projet.cotisation.dto.utilisateurs.UpdateMonProfilRequestDTO;
import gn.projet.cotisation.dto.utilisateurs.UpdateUtilisateurRequestDTO;
import gn.projet.cotisation.dto.utilisateurs.UtilisateurResponseDTO;
import gn.projet.cotisation.entity.Role;
import gn.projet.cotisation.entity.Utilisateur;
import gn.projet.cotisation.entity.Village;
import gn.projet.cotisation.exception.utilisateur.MotDePasseActuelIncorrectException;
import gn.projet.cotisation.exception.utilisateur.TelephoneDejaUtiliseException;
import gn.projet.cotisation.exception.utilisateur.UtilisateurNonGereException;
import gn.projet.cotisation.repository.role.RoleRepository;
import gn.projet.cotisation.repository.utilisateur.UtilisateurRepository;
import gn.projet.cotisation.repository.village.VillageRepository;
import gn.projet.cotisation.service.village.VillageAccessService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UtilisateurServiceImplTest {

    @Mock
    private UtilisateurRepository utilisateurRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private VillageRepository villageRepository;
    @Mock
    private VillageAccessService villageAccessService;
    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UtilisateurServiceImpl utilisateurService;

    private Utilisateur membreConnecte(String telephone, String motDePasseHache, Role role, Village village) {
        Utilisateur u = new Utilisateur();
        u.setId(1L);
        u.setNom("Barry");
        u.setPrenom("Mamadou");
        u.setTelephone(telephone);
        u.setMotDePasse(motDePasseHache);
        u.setRoles(new HashSet<>(Set.of(role)));
        u.setVillage(village);
        return u;
    }

    @Test
    void updateMonProfil_modifieNomPrenomTelephoneSansToucherRolesNiVillage() {
        Role roleMembre = new Role();
        roleMembre.setId(5L);
        roleMembre.setNom("MEMBRE");
        Village village = new Village(2L, "Tougué");
        Utilisateur connecte = membreConnecte("620000001", "hash-actuel", roleMembre, village);

        when(utilisateurRepository.findById(1L)).thenReturn(Optional.of(connecte));
        when(utilisateurRepository.findByTelephone("620000001")).thenReturn(Optional.of(connecte)); // lui-même
        when(utilisateurRepository.save(connecte)).thenReturn(connecte);

        UpdateMonProfilRequestDTO dto = new UpdateMonProfilRequestDTO(
                "Diallo", "Oury", "620000001", null, null
        );

        UtilisateurResponseDTO result = utilisateurService.updateMonProfil(connecte, dto);

        assertThat(result.nom()).isEqualTo("Diallo");
        assertThat(result.prenom()).isEqualTo("Oury");
        assertThat(connecte.getRoles()).containsExactly(roleMembre); // inchangé
        assertThat(connecte.getVillage()).isEqualTo(village);        // inchangé
        verify(passwordEncoder, never()).encode(any());
        verify(roleRepository, never()).findAllById(any());
        verify(villageRepository, never()).findById(any());
    }

    @Test
    void updateMonProfil_changeLeMotDePasseQuandLActuelEstCorrect() {
        Role roleMembre = new Role();
        roleMembre.setId(5L);
        roleMembre.setNom("MEMBRE");
        Utilisateur connecte = membreConnecte("620000001", "hash-actuel", roleMembre, null);

        when(utilisateurRepository.findById(1L)).thenReturn(Optional.of(connecte));
        when(utilisateurRepository.findByTelephone("620000001")).thenReturn(Optional.of(connecte));
        when(passwordEncoder.matches("ancien123", "hash-actuel")).thenReturn(true);
        when(passwordEncoder.encode("nouveau123")).thenReturn("hash-nouveau");
        when(utilisateurRepository.save(connecte)).thenReturn(connecte);

        UpdateMonProfilRequestDTO dto = new UpdateMonProfilRequestDTO(
                "Barry", "Mamadou", "620000001", "ancien123", "nouveau123"
        );

        utilisateurService.updateMonProfil(connecte, dto);

        ArgumentCaptor<Utilisateur> captor = ArgumentCaptor.forClass(Utilisateur.class);
        verify(utilisateurRepository).save(captor.capture());
        assertThat(captor.getValue().getMotDePasse()).isEqualTo("hash-nouveau");
    }

    @Test
    void updateMonProfil_refuseLeChangementQuandLeMotDePasseActuelEstIncorrect() {
        Role roleMembre = new Role();
        roleMembre.setId(5L);
        roleMembre.setNom("MEMBRE");
        Utilisateur connecte = membreConnecte("620000001", "hash-actuel", roleMembre, null);

        when(utilisateurRepository.findById(1L)).thenReturn(Optional.of(connecte));
        when(utilisateurRepository.findByTelephone("620000001")).thenReturn(Optional.of(connecte));
        when(passwordEncoder.matches("mauvais", "hash-actuel")).thenReturn(false);

        UpdateMonProfilRequestDTO dto = new UpdateMonProfilRequestDTO(
                "Barry", "Mamadou", "620000001", "mauvais", "nouveau123"
        );

        assertThatThrownBy(() -> utilisateurService.updateMonProfil(connecte, dto))
                .isInstanceOf(MotDePasseActuelIncorrectException.class);

        verify(utilisateurRepository, never()).save(any());
    }

    @Test
    void updateMonProfil_refuseUnChangementDeTelephoneSansMotDePasseActuel() {
        Role roleMembre = new Role();
        roleMembre.setId(5L);
        roleMembre.setNom("MEMBRE");
        Utilisateur connecte = membreConnecte("620000001", "hash-actuel", roleMembre, null);

        when(utilisateurRepository.findById(1L)).thenReturn(Optional.of(connecte));
        when(utilisateurRepository.findByTelephone("620000002")).thenReturn(Optional.empty());

        // Le téléphone change (620000001 -> 620000002) mais aucun motDePasseActuel n'est fourni : le
        // téléphone servant aussi de mot de passe de secours, ce changement DOIT être confirmé pareil.
        UpdateMonProfilRequestDTO dto = new UpdateMonProfilRequestDTO(
                "Barry", "Mamadou", "620000002", null, null
        );

        assertThatThrownBy(() -> utilisateurService.updateMonProfil(connecte, dto))
                .isInstanceOf(MotDePasseActuelIncorrectException.class);

        verify(utilisateurRepository, never()).save(any());
    }

    @Test
    void updateMonProfil_leveUneExceptionQuandLeNouveauTelephoneEstDejaPrisParUnAutre() {
        Role roleMembre = new Role();
        roleMembre.setId(5L);
        roleMembre.setNom("MEMBRE");
        Utilisateur connecte = membreConnecte("620000001", "hash-actuel", roleMembre, null);

        Utilisateur autre = new Utilisateur();
        autre.setId(99L);

        when(utilisateurRepository.findById(1L)).thenReturn(Optional.of(connecte));
        when(utilisateurRepository.findByTelephone("620000002")).thenReturn(Optional.of(autre));

        UpdateMonProfilRequestDTO dto = new UpdateMonProfilRequestDTO(
                "Barry", "Mamadou", "620000002", "ancien123", null
        );

        assertThatThrownBy(() -> utilisateurService.updateMonProfil(connecte, dto))
                .isInstanceOf(TelephoneDejaUtiliseException.class);

        verify(utilisateurRepository, never()).save(any());
    }

    private Role role(Long id, String nom) {
        Role r = new Role();
        r.setId(id);
        r.setNom(nom);
        return r;
    }

    private UpdateUtilisateurRequestDTO dtoModification(String telephone) {
        return new UpdateUtilisateurRequestDTO("Diallo", "Oury", telephone, null, Set.of(), null, Set.of());
    }

    @Test
    void update_unPresidentPeutModifierUnMembreDeSonVillage() {
        Village village = new Village(2L, "Tougué");
        Utilisateur president = new Utilisateur();
        president.setId(10L);
        president.setVillagesGeres(new HashSet<>(Set.of(village)));

        Role roleMembre = role(5L, "MEMBRE");
        Utilisateur membre = membreConnecte("620000001", "hash", roleMembre, village);

        when(utilisateurRepository.findById(1L)).thenReturn(Optional.of(membre));
        when(utilisateurRepository.findByTelephone("620000001")).thenReturn(Optional.of(membre));
        when(utilisateurRepository.save(membre)).thenReturn(membre);

        UtilisateurResponseDTO result = utilisateurService.update(1L, dtoModification("620000001"), president);

        assertThat(result.nom()).isEqualTo("Diallo");
        assertThat(membre.getRoles()).containsExactly(roleMembre); // inchangé : président ne peut pas y toucher
        assertThat(membre.getVillage()).isEqualTo(village);        // inchangé
        verify(roleRepository, never()).findAllById(any());
        verify(villageRepository, never()).findById(any());
    }

    @Test
    void update_unPresidentNePeutPasModifierUnUtilisateurHorsDeSesVillages() {
        Village villageGere = new Village(2L, "Tougué");
        Village autreVillage = new Village(3L, "Labé");
        Utilisateur president = new Utilisateur();
        president.setId(10L);
        president.setVillagesGeres(new HashSet<>(Set.of(villageGere)));

        Role roleMembre = role(5L, "MEMBRE");
        Utilisateur membreDunAutreVillage = membreConnecte("620000001", "hash", roleMembre, autreVillage);

        when(utilisateurRepository.findById(1L)).thenReturn(Optional.of(membreDunAutreVillage));

        assertThatThrownBy(() -> utilisateurService.update(1L, dtoModification("620000001"), president))
                .isInstanceOf(UtilisateurNonGereException.class);

        verify(utilisateurRepository, never()).save(any());
    }

    @Test
    void update_unAdminPeutModifierNImporteQuiYComprisRolesEtVillage() {
        Role roleAdmin = role(1L, "ADMIN");
        Utilisateur admin = new Utilisateur();
        admin.setId(10L);
        admin.setRoles(new HashSet<>(Set.of(roleAdmin)));

        Role roleMembre = role(5L, "MEMBRE");
        Village village = new Village(2L, "Tougué");
        Utilisateur cible = membreConnecte("620000001", "hash", roleMembre, village);

        Role roleTresorier = role(7L, "TRESORIER");
        when(utilisateurRepository.findById(1L)).thenReturn(Optional.of(cible));
        when(utilisateurRepository.findByTelephone("620000001")).thenReturn(Optional.of(cible));
        when(roleRepository.findAllById(Set.of(7L))).thenReturn(List.of(roleTresorier));
        when(utilisateurRepository.save(cible)).thenReturn(cible);

        UpdateUtilisateurRequestDTO dto = new UpdateUtilisateurRequestDTO(
                "Diallo", "Oury", "620000001", null, Set.of(7L), null, Set.of()
        );

        utilisateurService.update(1L, dto, admin);

        assertThat(cible.getRoles()).containsExactly(roleTresorier); // un ADMIN, lui, peut changer les rôles
        verify(roleRepository).findAllById(Set.of(7L));
    }

    @Test
    void delete_unPresidentPeutSupprimerUnMembreDeSonVillage() {
        Village village = new Village(2L, "Tougué");
        Utilisateur president = new Utilisateur();
        president.setId(10L);
        president.setVillagesGeres(new HashSet<>(Set.of(village)));

        Role roleMembre = role(5L, "MEMBRE");
        Utilisateur membre = membreConnecte("620000001", "hash", roleMembre, village);

        when(utilisateurRepository.findById(1L)).thenReturn(Optional.of(membre));

        utilisateurService.delete(1L, president);

        verify(utilisateurRepository).delete(membre);
    }

    @Test
    void delete_unPresidentNePeutPasSupprimerUnUtilisateurHorsDeSesVillages() {
        Village villageGere = new Village(2L, "Tougué");
        Village autreVillage = new Village(3L, "Labé");
        Utilisateur president = new Utilisateur();
        president.setId(10L);
        president.setVillagesGeres(new HashSet<>(Set.of(villageGere)));

        Role roleMembre = role(5L, "MEMBRE");
        Utilisateur membreDunAutreVillage = membreConnecte("620000001", "hash", roleMembre, autreVillage);

        when(utilisateurRepository.findById(1L)).thenReturn(Optional.of(membreDunAutreVillage));

        assertThatThrownBy(() -> utilisateurService.delete(1L, president))
                .isInstanceOf(UtilisateurNonGereException.class);

        verify(utilisateurRepository, never()).delete(any());
    }
}
