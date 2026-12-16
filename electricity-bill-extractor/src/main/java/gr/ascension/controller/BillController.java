package gr.ascension.controller;

import jakarta.validation.Valid;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.multipart.MultipartFile;

import gr.ascension.dto.BillExtractionResponse;
import gr.ascension.dto.BillSubmissionRequest;
import gr.ascension.model.ElectricityBill;
import gr.ascension.repository.ElectricityBillRepository;
import gr.ascension.service.BillExtractionService;
import gr.ascension.service.BillProcessingException;

@Controller
public class BillController {

	private final BillExtractionService extractionService;
	private final ElectricityBillRepository billRepository;

	public BillController(BillExtractionService extractionService, ElectricityBillRepository billRepository) {
		this.extractionService = extractionService;
		this.billRepository = billRepository;
	}

	@GetMapping("/bills/manual")
	public String manualEntry(Model model) {
		model.addAttribute("bill", new BillSubmissionRequest());
		model.addAttribute("extraction", null);
		return "review";
	}

	@PostMapping("/bills/extract")
	public String extract(@RequestParam("file") MultipartFile file, Model model) {
		try {
			BillExtractionResponse extraction = extractionService.extract(file);
			model.addAttribute("extraction", extraction);
			model.addAttribute("bill", toSubmissionRequest(extraction));
			return "review";
		} catch (BillProcessingException exception) {
			model.addAttribute("error", exception.getMessage());
			return "index";
		}
	}

	@PostMapping("/bills/submit")
	public String submit(
			@Valid @ModelAttribute("bill") BillSubmissionRequest request,
			BindingResult bindingResult,
			Model model) {
		if (bindingResult.hasErrors()) {
			model.addAttribute("extraction", null);
			return "review";
		}

		ElectricityBill savedBill = billRepository.save(new ElectricityBill(
				request.getFullName().trim(),
				request.getAddress().trim(),
				request.getPostalCode().trim(),
				request.getCityArea().trim(),
				request.getSupplyNumber().trim()));
		model.addAttribute("bill", savedBill);
		return "submitted";
	}

	private BillSubmissionRequest toSubmissionRequest(BillExtractionResponse extraction) {
		BillSubmissionRequest request = new BillSubmissionRequest();
		request.setFullName(extraction.getFullName());
		request.setAddress(extraction.getAddress());
		request.setPostalCode(extraction.getPostalCode());
		request.setCityArea(extraction.getCityArea());
		request.setSupplyNumber(extraction.getSupplyNumber());
		return request;
	}
}
