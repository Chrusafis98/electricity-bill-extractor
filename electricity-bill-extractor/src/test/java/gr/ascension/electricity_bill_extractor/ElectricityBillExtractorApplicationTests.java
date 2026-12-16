package gr.ascension.electricity_bill_extractor;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {"ai.provider=openai", "openai.api-key="})
@AutoConfigureMockMvc
class ElectricityBillExtractorApplicationTests {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void contextLoads() {
	}

	@Test
	void homepageShowsBillUploadForm() throws Exception {
		mockMvc.perform(get("/"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Choose a bill to extract")))
				.andExpect(content().string(containsString("Enter the bill details manually instead")));
	}

	@Test
	void manualEntryWorksWithoutApiKey() throws Exception {
		mockMvc.perform(get("/bills/manual"))
				.andExpect(status().isOk())
				.andExpect(view().name("review"))
				.andExpect(content().string(containsString("No AI extraction was performed")))
				.andExpect(content().string(containsString("Save entered details")));
	}

	@Test
	void missingApiKeyShowsHelpfulMessageInsteadOfServerError() throws Exception {
		MockMultipartFile bill = new MockMultipartFile(
				"file", "bill.pdf", "application/pdf", "%PDF-1.7 test".getBytes());

		mockMvc.perform(multipart("/bills/extract").file(bill))
				.andExpect(status().isOk())
				.andExpect(view().name("index"))
				.andExpect(content().string(containsString("Set the OPENAI_API_KEY environment variable")));
	}

	@Test
	void uploadWithWrongFileSignatureIsRejected() throws Exception {
		MockMultipartFile renamedTextFile = new MockMultipartFile(
				"file", "bill.pdf", "application/pdf", "not really a PDF".getBytes());

		mockMvc.perform(multipart("/bills/extract").file(renamedTextFile))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("does not look like a PDF, JPG, or PNG")));
	}

	@Test
	void reviewedFieldsCanBeValidatedAndSaved() throws Exception {
		mockMvc.perform(post("/bills/submit")
				.param("fullName", "Eleni Example")
				.param("address", "Example Street 12")
				.param("postalCode", "10558")
				.param("cityArea", "Athens")
				.param("supplyNumber", "123456789012"))
				.andExpect(status().isOk())
				.andExpect(view().name("submitted"))
				.andExpect(content().string(containsString("Eleni Example")))
				.andExpect(content().string(containsString("123456789012")));
	}

}
