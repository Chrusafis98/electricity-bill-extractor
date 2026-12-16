package gr.ascension.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.multipart.MultipartFile;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.pdmodel.PDDocument;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import gr.ascension.dto.BillExtractionResponse;

@Service
public class OpenAIService {

	private static final int MAX_LOCAL_PDF_PAGES = 8;

	private final RestClient restClient;
	private final ObjectMapper objectMapper;
	private final String provider;
	private final String apiKey;
	private final String model;
	private final String ollamaModel;
	private final double inputUsdPerMillion;
	private final double outputUsdPerMillion;
	private final double usdToEur;

	public OpenAIService(
			RestClient restClient,
			ObjectMapper objectMapper,
			@Value("${ai.provider:ollama}") String provider,
			@Value("${openai.api-key:}") String apiKey,
			@Value("${openai.model:gpt-6-luna}") String model,
			@Value("${ollama.model:gemma3:4b}") String ollamaModel,
			@Value("${openai.input-usd-per-million:0.10}") double inputUsdPerMillion,
			@Value("${openai.output-usd-per-million:0.50}") double outputUsdPerMillion,
			@Value("${openai.usd-to-eur:0.92}") double usdToEur) {
		this.restClient = restClient;
		this.objectMapper = objectMapper;
		this.provider = provider;
		this.apiKey = apiKey;
		this.model = model;
		this.ollamaModel = ollamaModel;
		this.inputUsdPerMillion = inputUsdPerMillion;
		this.outputUsdPerMillion = outputUsdPerMillion;
		this.usdToEur = usdToEur;
	}

	public BillExtractionResponse extract(MultipartFile file) {
		boolean useOllama = "ollama".equalsIgnoreCase(provider);
		if (!useOllama && (apiKey == null || apiKey.isBlank())) {
			throw new BillProcessingException("AI extraction is not configured. Set the OPENAI_API_KEY environment variable, then restart the app.");
		}

		long startedAt = System.nanoTime();
		try {
			if (useOllama) {
				return extractWithOllama(file, startedAt);
			}

			Map<String, Object> response = restClient.post()
					.uri("/responses")
					.body(createRequest(file))
					.retrieve()
					.body(new ParameterizedTypeReference<>() {});

			if (response == null) {
				throw new BillProcessingException("The AI provider returned an empty response. Please try again.");
			}

			String json = findOutputText(response);
			Map<?, ?> fields = objectMapper.readValue(json, Map.class);
			Map<?, ?> usage = asMap(response.get("usage"));
			int inputTokens = asInteger(usage.get("input_tokens"));
			int outputTokens = asInteger(usage.get("output_tokens"));

			BillExtractionResponse result = new BillExtractionResponse();
			result.setFullName(asText(fields.get("fullName")));
			result.setAddress(asText(fields.get("address")));
			result.setPostalCode(asText(fields.get("postalCode")));
			result.setCityArea(asText(fields.get("cityArea")));
			result.setSupplyNumber(asText(fields.get("supplyNumber")));
			result.setResponseTimeMs((System.nanoTime() - startedAt) / 1_000_000);
			result.setInputTokens(inputTokens);
			result.setOutputTokens(outputTokens);
			result.setEstimatedCostEur(estimateCostEur(inputTokens, outputTokens));
			result.setModel(model);
			return result;
		} catch (BillProcessingException exception) {
			throw exception;
		} catch (RestClientResponseException exception) {
			throw new BillProcessingException(
					providerErrorPrefix() + " returned HTTP " + exception.getStatusCode().value()
							+ (useOllama
									? ". Check that the selected Ollama model is installed and try again."
									: ". Check the API key, account limits, and provider status, then try again."), exception);
		} catch (RestClientException exception) {
			throw new BillProcessingException(useOllama
					? "The local Ollama request failed or took too long. Confirm Ollama is running with model "
							+ ollamaModel + " and retry; local image extraction can take several minutes."
					: "Could not reach the AI provider. Check your internet connection and try again.", exception);
		} catch (JacksonException | IllegalArgumentException exception) {
			throw new BillProcessingException("The AI response could not be read as bill data. Please try again or enter the fields manually.", exception);
		}
	}

	private BillExtractionResponse extractWithOllama(MultipartFile file, long startedAt) {
		Map<String, Object> response = restClient.post()
				.uri("/api/chat")
				.body(createOllamaRequest(file))
				.retrieve()
				.body(new ParameterizedTypeReference<>() {});

		if (response == null) {
			throw new BillProcessingException("Ollama returned an empty response. Check that the local model is running.");
		}

		Map<?, ?> message = asMap(response.get("message"));
		String json = asText(message.get("content"));
		if (json == null) {
			throw new BillProcessingException("Ollama did not return extracted text. Please retry the bill.");
		}

		Map<?, ?> fields = objectMapper.readValue(stripMarkdownFence(json), Map.class);
		BillExtractionResponse result = mapFields(fields);
		result.setResponseTimeMs((System.nanoTime() - startedAt) / 1_000_000);
		result.setInputTokens(asInteger(response.get("prompt_eval_count")));
		result.setOutputTokens(asInteger(response.get("eval_count")));
		result.setEstimatedCostEur(0);
		result.setModel(ollamaModel + " · local Ollama (no API charge)");
		return result;
	}

	private Map<String, Object> createOllamaRequest(MultipartFile file) {
		Map<String, Object> message = new LinkedHashMap<>();
		message.put("role", "user");
		message.put("content", extractionInstructions() + " Return only the requested JSON object.");
		message.put("images", localImages(file));

		Map<String, Object> request = new LinkedHashMap<>();
		request.put("model", ollamaModel);
		request.put("messages", List.of(message));
		request.put("format", responseSchema());
		request.put("stream", false);
		return request;
	}

	private List<String> localImages(MultipartFile file) {
		String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
		if (!filename.toLowerCase().endsWith(".pdf")) {
			return List.of(Base64.getEncoder().encodeToString(readBytes(file)));
		}

		try (PDDocument document = Loader.loadPDF(readBytes(file))) {
			if (document.getNumberOfPages() > MAX_LOCAL_PDF_PAGES) {
				throw new BillProcessingException("Local extraction supports PDF files up to " + MAX_LOCAL_PDF_PAGES
						+ " pages. Split the PDF or upload page images instead.");
			}

			PDFRenderer renderer = new PDFRenderer(document);
			List<String> images = new ArrayList<>();
			for (int page = 0; page < document.getNumberOfPages(); page++) {
				BufferedImage image = renderer.renderImageWithDPI(page, 120, ImageType.RGB);
				ByteArrayOutputStream output = new ByteArrayOutputStream();
				if (!ImageIO.write(image, "jpeg", output)) {
					throw new BillProcessingException("A PDF page could not be converted for local AI processing.");
				}
				images.add(Base64.getEncoder().encodeToString(output.toByteArray()));
			}
			return images;
		} catch (IOException exception) {
			throw new BillProcessingException("The PDF could not be prepared for local AI processing.", exception);
		}
	}

	private BillExtractionResponse mapFields(Map<?, ?> fields) {
		BillExtractionResponse result = new BillExtractionResponse();
		result.setFullName(asText(fields.get("fullName")));
		result.setAddress(asText(fields.get("address")));
		result.setPostalCode(asText(fields.get("postalCode")));
		result.setCityArea(asText(fields.get("cityArea")));
		result.setSupplyNumber(asText(fields.get("supplyNumber")));
		return result;
	}

	private String stripMarkdownFence(String text) {
		String trimmed = text.trim();
		if (trimmed.startsWith("```")) {
			int firstLineEnd = trimmed.indexOf('\n');
			int closingFence = trimmed.lastIndexOf("```");
			if (firstLineEnd >= 0 && closingFence > firstLineEnd) {
				return trimmed.substring(firstLineEnd + 1, closingFence).trim();
			}
		}
		return trimmed;
	}

	private String providerErrorPrefix() {
		return "ollama".equalsIgnoreCase(provider) ? "Ollama" : "The AI provider";
	}

	private Map<String, Object> createRequest(MultipartFile file) {
		String filename = file.getOriginalFilename() == null ? "electricity-bill" : file.getOriginalFilename();
		String encodedFile = Base64.getEncoder().encodeToString(readBytes(file));
		List<Map<String, Object>> content = new ArrayList<>();
		content.add(Map.of("type", "input_text", "text", extractionInstructions()));

		String extension = filename.substring(filename.lastIndexOf('.') + 1).toLowerCase();
		if ("pdf".equals(extension)) {
			content.add(Map.of(
					"type", "input_file",
					"filename", filename,
					"file_data", "data:application/pdf;base64," + encodedFile));
		} else {
			String mimeType = "png".equals(extension) ? "image/png" : "image/jpeg";
			content.add(Map.of(
					"type", "input_image",
					"image_url", "data:" + mimeType + ";base64," + encodedFile,
					"detail", "high"));
		}

		Map<String, Object> request = new LinkedHashMap<>();
		request.put("model", model);
		request.put("input", List.of(Map.of("role", "user", "content", content)));
		request.put("text", Map.of("format", Map.of(
				"type", "json_schema",
				"name", "greek_electricity_bill",
				"strict", true,
				"schema", responseSchema())));
		return request;
	}

	private Map<String, Object> responseSchema() {
		Map<String, Object> properties = new LinkedHashMap<>();
		for (String field : List.of("fullName", "address", "postalCode", "cityArea", "supplyNumber")) {
			properties.put(field, Map.of("type", List.of("string", "null")));
		}
		return Map.of(
				"type", "object",
				"properties", properties,
				"required", List.of("fullName", "address", "postalCode", "cityArea", "supplyNumber"),
				"additionalProperties", false);
	}

	private String extractionInstructions() {
		return "Read the attached Greek electricity bill and extract only these fields: "
				+ "fullName (account holder), address (street and house number), postalCode, "
				+ "cityArea, and supplyNumber (the electricity connection/supply number, not a payment code). "
				+ "Bills may come from any Greek electricity provider and may be scanned or photographed. "
				+ "Preserve Greek spelling and digits exactly as printed. Normalize the postal code to five digits "
				+ "only when those digits are clearly visible. Never guess or infer missing values; return null "
				+ "for any field that cannot be read with confidence. Ignore tax identifiers, payment codes, "
				+ "QR codes, barcodes, and meter readings.";
	}

	private byte[] readBytes(MultipartFile file) {
		try {
			return file.getBytes();
		} catch (java.io.IOException exception) {
			throw new BillProcessingException("The uploaded file could not be read.", exception);
		}
	}

	private String findOutputText(Map<?, ?> response) {
		Object outputValue = response.get("output");
		if (outputValue instanceof List<?> output) {
			for (Object item : output) {
				Map<?, ?> message = asMap(item);
				if (!"message".equals(message.get("type"))) {
					continue;
				}
				Object contentValue = message.get("content");
				if (contentValue instanceof List<?> content) {
					for (Object part : content) {
						Map<?, ?> textPart = asMap(part);
						if ("output_text".equals(textPart.get("type")) && textPart.get("text") instanceof String text) {
							return text;
						}
					}
				}
			}
		}
		throw new BillProcessingException("The AI provider did not return extracted text. Please retry the bill.");
	}

	private Map<?, ?> asMap(Object value) {
		return value instanceof Map<?, ?> map ? map : Map.of();
	}

	private String asText(Object value) {
		return value instanceof String text && !text.isBlank() ? text.trim() : null;
	}

	private int asInteger(Object value) {
		return value instanceof Number number ? number.intValue() : 0;
	}

	private double estimateCostEur(int inputTokens, int outputTokens) {
		double costUsd = (inputTokens * inputUsdPerMillion + outputTokens * outputUsdPerMillion) / 1_000_000d;
		return Math.round(costUsd * usdToEur * 1_000_000d) / 1_000_000d;
	}

}
