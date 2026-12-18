package com.agrixpert.shared.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Client IP of the current request. Behind the ALB, server.forward-headers-strategy=framework makes
 * getRemoteAddr() return the X-Forwarded-For client address.
 */
public final class ClientIp {

	private ClientIp() {
	}

	public static String current() {
		if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
			HttpServletRequest request = attributes.getRequest();
			return request.getRemoteAddr();
		}
		return null;
	}
}
