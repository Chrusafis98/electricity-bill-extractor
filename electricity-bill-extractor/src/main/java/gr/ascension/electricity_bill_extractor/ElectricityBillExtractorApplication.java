package gr.ascension.electricity_bill_extractor;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = "gr.ascension")
@EntityScan("gr.ascension.model")
@EnableJpaRepositories("gr.ascension.repository")
public class ElectricityBillExtractorApplication {

	public static void main(String[] args) {
		SpringApplication.run(ElectricityBillExtractorApplication.class, args);
	}

}
