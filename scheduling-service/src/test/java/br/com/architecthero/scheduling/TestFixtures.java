package br.com.architecthero.scheduling;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.domain.enums.BrazilianState;
import br.com.architecthero.commons.domain.enums.Specialty;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.vo.Address;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.domain.vo.ExamResult;
import br.com.architecthero.commons.domain.vo.FullName;
import br.com.architecthero.commons.domain.vo.PhoneNumber;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.JwtClaims;
import br.com.architecthero.scheduling.domain.model.CareUnit;
import br.com.architecthero.scheduling.domain.model.Doctor;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.UUID;

public final class TestFixtures {

    public static final String TEST_JWT_SECRET =
            "test-jwt-secret-key-for-scheduling-service-at-least-32-bytes";
    public static final String TEST_ISSUER = "architect-hero-auth";

    public static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");
    // Monday 2026-12-07 10:00 America/Sao_Paulo
    public static final LocalDateTime FIXED_NOW_LOCAL = LocalDateTime.of(2026, 12, 7, 10, 0);
    public static final Instant FIXED_NOW_INSTANT = FIXED_NOW_LOCAL.atZone(SAO_PAULO).toInstant();

    private TestFixtures() {
    }

    public static ClockProvider fixedClock() {
        return new ClockProvider() {
            @Override
            public Instant now() {
                return FIXED_NOW_INSTANT;
            }

            @Override
            public ZoneId zoneId() {
                return SAO_PAULO;
            }
        };
    }

    public static Address sampleAddress() {
        return new Address(
                "Av. Paulista",
                "1000",
                "Conjunto 42",
                "Bela Vista",
                "São Paulo",
                BrazilianState.SP,
                "01310-100"
        );
    }

    public static CareUnit sampleUnit() {
        CareUnit unit = CareUnit.create(
                new FullName("Unidade Paulista"),
                new Email("contato@paulista.med.br"),
                new PhoneNumber("1133334444"),
                sampleAddress(),
                FIXED_NOW_INSTANT
        );
        unit.clearDomainEvents();
        return unit;
    }

    public static Doctor sampleDoctor(UUID unitId) {
        Doctor doctor = Doctor.create(
                UUID.randomUUID(),
                new FullName("Dr. Carlos Silva"),
                new Email("carlos.silva@hospital.com"),
                new PhoneNumber("11988887777"),
                "CRM-SP-123456",
                Specialty.CARDIOLOGIA,
                unitId,
                FIXED_NOW_INSTANT
        );
        doctor.clearDomainEvents();
        return doctor;
    }

    public static ExamResult sampleExam() {
        return new ExamResult(
                "Eletrocardiograma",
                "Ritmo sinusal normal",
                FIXED_NOW_LOCAL.plusDays(1),
                "Sem alterações"
        );
    }

    public static AuthenticatedUser doctorUser() {
        return new AuthenticatedUser(UUID.randomUUID(), "Dr. House", "house@hospital.com", UserRole.MEDICO);
    }

    public static AuthenticatedUser nurseUser() {
        return new AuthenticatedUser(UUID.randomUUID(), "Enf. Joy", "joy@hospital.com", UserRole.ENFERMEIRA);
    }

    public static AuthenticatedUser patientUser(UUID patientId) {
        return new AuthenticatedUser(patientId, "João Paciente", "joao@email.com", UserRole.PACIENTE);
    }

    public static String generateJwt(AuthenticatedUser user) {
        return generateJwt(user, JwtClaims.ACCESS_TOKEN, TEST_ISSUER, TEST_JWT_SECRET, 3600);
    }

    public static String generateJwt(
            AuthenticatedUser user,
            String tokenType,
            String issuer,
            String secret,
            long expiresInSeconds
    ) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .subject(user.userId().toString())
                .claim(JwtClaims.USER_ID, user.userId().toString())
                .claim(JwtClaims.NAME, user.name())
                .claim(JwtClaims.EMAIL, user.email())
                .claim(JwtClaims.ROLE, user.role().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(expiresInSeconds)))
                .signWith(key);
        if (tokenType != null) {
            builder.claim(JwtClaims.TOKEN_TYPE, tokenType);
        }
        if (issuer != null) {
            builder.issuer(issuer);
        }
        return builder.compact();
    }
}
