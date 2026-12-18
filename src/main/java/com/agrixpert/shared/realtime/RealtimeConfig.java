package com.agrixpert.shared.realtime;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * STOMP over WebSocket for chat (spec 3.9, built in M4). One API instance uses the in-memory broker;
 * with two or more ECS tasks, switch to enableStompBrokerRelay(...) pointing at Amazon MQ (RabbitMQ).
 *
 * Topics planned for M4: /topic/consultations/{id} (message:new, message:read, consultation:status).
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSocketMessageBroker
class RealtimeConfig implements WebSocketMessageBrokerConfigurer {

	private final StompAuthInterceptor authInterceptor;

	RealtimeConfig(StompAuthInterceptor authInterceptor) {
		this.authInterceptor = authInterceptor;
	}

	@Override
	public void registerStompEndpoints(StompEndpointRegistry registry) {
		// Mobile clients connect directly (no browser origin); the admin portal is not a chat client.
		registry.addEndpoint("/ws").setAllowedOriginPatterns("*");
	}

	@Override
	public void configureMessageBroker(MessageBrokerRegistry registry) {
		registry.enableSimpleBroker("/topic", "/queue").setHeartbeatValue(new long[] { 10000, 10000 })
			.setTaskScheduler(heartbeatScheduler());
		registry.setApplicationDestinationPrefixes("/app");
		registry.setUserDestinationPrefix("/user");
	}

	@Override
	public void configureClientInboundChannel(ChannelRegistration registration) {
		registration.interceptors(authInterceptor);
	}

	private static org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler heartbeatScheduler() {
		var scheduler = new org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler();
		scheduler.setPoolSize(1);
		scheduler.setThreadNamePrefix("ws-heartbeat-");
		scheduler.initialize();
		return scheduler;
	}
}
