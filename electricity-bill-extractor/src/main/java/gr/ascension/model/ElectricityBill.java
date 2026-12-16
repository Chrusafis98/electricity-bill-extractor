package gr.ascension.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "electricity_bill_submissions")
public class ElectricityBill {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 160)
	private String fullName;

	@Column(nullable = false, length = 240)
	private String address;

	@Column(nullable = false, length = 5)
	private String postalCode;

	@Column(nullable = false, length = 120)
	private String cityArea;

	@Column(nullable = false, length = 64)
	private String supplyNumber;

	@Column(nullable = false)
	private Instant submittedAt;

	protected ElectricityBill() {
	}

	public ElectricityBill(String fullName, String address, String postalCode, String cityArea, String supplyNumber) {
		this.fullName = fullName;
		this.address = address;
		this.postalCode = postalCode;
		this.cityArea = cityArea;
		this.supplyNumber = supplyNumber;
		this.submittedAt = Instant.now();
	}

	public Long getId() { return id; }
	public String getFullName() { return fullName; }
	public String getAddress() { return address; }
	public String getPostalCode() { return postalCode; }
	public String getCityArea() { return cityArea; }
	public String getSupplyNumber() { return supplyNumber; }
	public Instant getSubmittedAt() { return submittedAt; }
}

