package com.krikbuzz.auth;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Issues signed (HS256) access tokens. The role travels inside the token and is checked on every request. */
@Service
public class TokenService {
    private final JwtEncoder encoder;
    private final AuthProperties props;

    public TokenService(JwtEncoder encoder, AuthProperties props) {
        this.encoder = encoder;
        this.props = props;
    }

    /** "Remember me" tokens last for days, the others for jwt-minutes. */
    public String issue(AppUser u, boolean remember) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(u.id().toString())
                .issuedAt(now)
                .expiresAt(remember ? now.plus(props.rememberDays(), ChronoUnit.DAYS)
                        : now.plus(props.jwtMinutes(), ChronoUnit.MINUTES))
                .claim("role", u.role())
                .claim("email", u.email())
                .claim("name", u.name())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
