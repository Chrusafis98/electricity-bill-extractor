package gr.ascension.validation;

import java.io.IOException;
import java.util.Locale;

import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import gr.ascension.service.BillProcessingException;

@Component
public class BillValidator {

	private static final long MAX_FILE_SIZE = 20L * 1024 * 1024;

	public void validate(MultipartFile file) {
		if (file == null || file.isEmpty()) {
			throw new BillProcessingException("Choose a non-empty PDF, JPG, or PNG bill.");
		}
		if (file.getSize() > MAX_FILE_SIZE) {
			throw new BillProcessingException("The file is larger than the 20 MB upload limit.");
		}

		String filename = file.getOriginalFilename();
		String extension = filename == null || !filename.contains(".")
				? ""
				: filename.substring(filename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
		byte[] bytes;
		try {
			bytes = file.getBytes();
		} catch (IOException exception) {
			throw new BillProcessingException("The uploaded file could not be read. Please try again.", exception);
		}

		boolean valid = switch (extension) {
			case "pdf" -> startsWith(bytes, new byte[] {'%', 'P', 'D', 'F', '-'});
			case "jpg", "jpeg" -> startsWith(bytes, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
			case "png" -> startsWith(bytes, new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
			default -> false;
		};

		if (!valid) {
			throw new BillProcessingException("This file does not look like a PDF, JPG, or PNG. Check the file type and try again.");
		}
	}

	private boolean startsWith(byte[] input, byte[] signature) {
		if (input.length < signature.length) {
			return false;
		}
		for (int index = 0; index < signature.length; index++) {
			if (input[index] != signature[index]) {
				return false;
			}
		}
		return true;
	}

}
