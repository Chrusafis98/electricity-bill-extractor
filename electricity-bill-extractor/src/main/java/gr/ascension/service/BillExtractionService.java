package gr.ascension.service;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import gr.ascension.dto.BillExtractionResponse;
import gr.ascension.validation.BillValidator;

@Service
public class BillExtractionService {

	private final BillValidator validator;
	private final OpenAIService openAIService;

	public BillExtractionService(BillValidator validator, OpenAIService openAIService) {
		this.validator = validator;
		this.openAIService = openAIService;
	}

	public BillExtractionResponse extract(MultipartFile file) {
		validator.validate(file);
		return openAIService.extract(file);
	}

}
