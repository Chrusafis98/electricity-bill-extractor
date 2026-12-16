package gr.ascension.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class OpenAIConfig {

	@Bean
	RestClient openAiRestClient(
			@Value("${ai.provider:ollama}") String provider,
			@Value("${openai.api-key:}") String apiKey,
			@Value("${openai.base-url:https://api.openai.com/v1}") String openAiBaseUrl,
			@Value("${ollama.base-url:http://127.0.0.1:11434}") String ollamaBaseUrl) {
		HttpClient httpClient = HttpClient.newBuilder()
				.connectTimeout(Duration.ofSeconds(10))
				.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout("ollama".equalsIgnoreCase(provider)
				? Duration.ofMinutes(5)
				: Duration.ofSeconds(90));

		String baseUrl = "ollama".equalsIgnoreCase(provider) ? ollamaBaseUrl : openAiBaseUrl;
		return RestClient.builder()
				.baseUrl(baseUrl)
				.requestFactory(requestFactory)
				.defaultHeaders(headers -> {
					if (!"ollama".equalsIgnoreCase(provider) && apiKey != null && !apiKey.isBlank()) {
						headers.setBearerAuth(apiKey);
					}
					headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
				})
				.build();
	}

    

}
