package com.agrixpert.support;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

import com.jayway.jsonpath.JsonPath;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** Small MockMvc wrapper for JSON calls through the full security filter chain. */
public final class Api {

	private final MockMvc mvc;

	public Api(WebApplicationContext context) {
		this.mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
	}

	public Response post(String path, String json) {
		return post(path, json, null);
	}

	public Response post(String path, String json, String bearer) {
		return send(MockMvcRequestBuilders.post(path).contentType(MediaType.APPLICATION_JSON).content(json), bearer);
	}

	public Response put(String path, String json, String bearer) {
		return send(MockMvcRequestBuilders.put(path).contentType(MediaType.APPLICATION_JSON).content(json), bearer);
	}

	public Response patch(String path, String json, String bearer) {
		return send(MockMvcRequestBuilders.patch(path).contentType(MediaType.APPLICATION_JSON).content(json), bearer);
	}

	public Response get(String path, String bearer) {
		return send(MockMvcRequestBuilders.get(path), bearer);
	}

	public Response delete(String path, String bearer) {
		return send(MockMvcRequestBuilders.delete(path), bearer);
	}

	private Response send(MockHttpServletRequestBuilder request, String bearer) {
		if (bearer != null) {
			request.header("Authorization", "Bearer " + bearer);
		}
		try {
			MvcResult result = mvc.perform(request).andReturn();
			return new Response(result.getResponse().getStatus(),
					result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
		}
		catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	public record Response(int status, String body) {

		public <T> T json(String path) {
			return JsonPath.read(body, path);
		}

		@Override
		public String toString() {
			return status + " " + body;
		}
	}
}
