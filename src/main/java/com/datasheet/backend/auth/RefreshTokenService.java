package com.datasheet.backend.auth;

import com.datasheet.backend.common.BusinessException;
import com.datasheet.backend.security.JwtService;
import com.datasheet.backend.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class RefreshTokenService {

	private static final Duration ROTATION_GRACE = Duration.ofSeconds(15);

	private final RefreshTokenRepository refreshTokenRepository;
	private final JwtService jwtService;
	private final SecureRandom secureRandom = new SecureRandom();
	/** 방금 회전으로 폐기한 토큰. 겹친 갱신 요청은 이 시간 동안 로그아웃하지 않는다. */
	private final Map<String, Instant> recentlyRotated = new ConcurrentHashMap<>();

	@Transactional
	public String issue(User user) {
		String rawToken = generateRawToken();
		LocalDateTime expiresAt = LocalDateTime.now()
				.plusSeconds(jwtService.getRefreshExpirationMs() / 1000);

		RefreshToken refreshToken = RefreshToken.builder()
				.user(user)
				.tokenHash(hash(rawToken))
				.expiresAt(expiresAt)
				.build();
		refreshTokenRepository.save(refreshToken);
		return rawToken;
	}

	@Transactional
	public User rotateAndGetUser(String rawToken) {
		String tokenHash = hash(rawToken);
		RefreshToken stored = refreshTokenRepository.findByTokenHash(tokenHash)
				.orElseThrow(() -> new BusinessException(
						"INVALID_REFRESH_TOKEN",
						"유효하지 않은 Refresh Token입니다.",
						HttpStatus.UNAUTHORIZED
				));

		if (!stored.isUsable()) {
			boolean expired = !stored.getExpiresAt().isAfter(LocalDateTime.now());
			if (expired || !reusedAfterRotation(tokenHash)) {
				throw new BusinessException(
						"INVALID_REFRESH_TOKEN",
						"만료되었거나 폐기된 Refresh Token입니다.",
						HttpStatus.UNAUTHORIZED
				);
			}
			return requireActiveUser(stored);
		}

		User user = requireActiveUser(stored);
		recentlyRotated.put(tokenHash, Instant.now());
		stored.revoke();
		return user;
	}

	private User requireActiveUser(RefreshToken stored) {
		User user = stored.getUser();
		if (!user.isActive() || user.isLocked()) {
			stored.revoke();
			throw new BusinessException(
					"ACCOUNT_UNAVAILABLE",
					"사용할 수 없는 계정입니다.",
					HttpStatus.FORBIDDEN
			);
		}
		return user;
	}

	@Transactional
	public void revoke(String rawToken) {
		if (rawToken == null || rawToken.isBlank()) {
			return;
		}
		refreshTokenRepository.findByTokenHash(hash(rawToken))
				.ifPresent(RefreshToken::revoke);
	}

	@Transactional
	public void revokeAllForUser(Long userId) {
		refreshTokenRepository.revokeAllByUserId(userId);
	}

	private boolean reusedAfterRotation(String tokenHash) {
		Instant rotatedAt = recentlyRotated.get(tokenHash);
		if (rotatedAt == null) {
			return false;
		}
		if (rotatedAt.plus(ROTATION_GRACE).isBefore(Instant.now())) {
			recentlyRotated.remove(tokenHash);
			return false;
		}
		return true;
	}

	private String generateRawToken() {
		byte[] bytes = new byte[32];
		secureRandom.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private String hash(String rawToken) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			byte[] hashed = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(hashed);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 not available", e);
		}
	}
}
