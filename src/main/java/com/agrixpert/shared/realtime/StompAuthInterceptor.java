package com.agrixpert.shared.realtime;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Authenticates the STOMP CONNECT frame with the same access token as REST
 * ({@code Authorization: Bearer <token>} native header). Frames from unauthenticated sessions are
 * rejected. Per-consultation SUBSCRIBE checks are added in M4.
 */
@Component
class StompAuthInterceptor implements ChannelInterceptor {

	private final JwtDecoder jwtDecoder;

	StompAuthInterceptor(JwtDecoder jwtDecoder) {
		this.jwtDecoder = jwtDecoder;
	}

	@Override
	public Message<?> preSend(Message<?> message, MessageChannel channel) {
		StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
		if (accessor == null || accessor.getCommand() == null) {
			return message;
		}
		if (StompCommand.CONNECT.equals(accessor.getCommand())) {
			String header = accessor.getFirstNativeHeader("Authorization");
			if (header == null || !header.startsWith("Bearer ")) {
				throw new MessageDeliveryException("Missing bearer token");
			}
			try {
				Jwt jwt = jwtDecoder.decode(header.substring(7));
				accessor.setUser(new JwtAuthenticationToken(jwt));
			}
			catch (JwtException ex) {
				throw new MessageDeliveryException("Invalid token");
			}
		}
		else if (accessor.getUser() == null && !StompCommand.DISCONNECT.equals(accessor.getCommand())) {
			throw new MessageDeliveryException("Not authenticated");
		}
		return message;
	}
}
