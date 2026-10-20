package SkillLinkBackend.SkillLink.services.impl;

import SkillLinkBackend.SkillLink.messaging.events.SuscripcionCreadaEvent;
import SkillLinkBackend.SkillLink.messaging.producers.SkillLinkEventProducer;
import SkillLinkBackend.SkillLink.models.dto.SuscripcionInteresDto;
import SkillLinkBackend.SkillLink.models.entities.SuscripcionInteres;
import SkillLinkBackend.SkillLink.models.requests.SuscribirRequest;
import SkillLinkBackend.SkillLink.repositories.SuscripcionInteresRepository;
import SkillLinkBackend.SkillLink.services.SuscripcionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SuscripcionServiceImpl implements SuscripcionService {

    private final SuscripcionInteresRepository repository;
    private final SkillLinkEventProducer eventProducer;

    @Override
    @Transactional
    public SuscripcionInteresDto suscribir(SuscribirRequest request) {
        String email = request.getEmail().trim().toLowerCase();
        SuscripcionInteres suscripcion = repository.findByEmailIgnoreCase(email).orElseGet(() -> {
            SuscripcionInteres nueva = new SuscripcionInteres();
            nueva.setEmail(email);
            SuscripcionInteres guardada = repository.save(nueva);
            eventProducer.publicarSuscripcionCreada(new SuscripcionCreadaEvent(
                    guardada.getEmail(),
                    guardada.getCreadoEn() != null ? guardada.getCreadoEn() : LocalDateTime.now()
            ));
            return guardada;
        });
        return aDto(suscripcion);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SuscripcionInteresDto> listar() {
        return repository.findAll().stream().map(this::aDto).toList();
    }

    private SuscripcionInteresDto aDto(SuscripcionInteres s) {
        return new SuscripcionInteresDto(s.getId(), s.getEmail(), s.getTipo(), s.getCreadoEn());
    }
}
