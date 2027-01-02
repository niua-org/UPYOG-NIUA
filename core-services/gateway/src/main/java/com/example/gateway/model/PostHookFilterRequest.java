package com.example.gateway.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PostHookFilterRequest {

	@JsonProperty("Request")
	private String request;

	@JsonProperty("Response")
	private String response;

}