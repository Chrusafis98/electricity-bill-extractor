package gr.ascension.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class BillSubmissionRequest {
	@NotBlank(message = "Enter the account holder's full name.")
	@Size(max = 160, message = "Name must be 160 characters or fewer.")
	private String fullName;

	@NotBlank(message = "Enter the street name and house number.")
	@Size(max = 240, message = "Address must be 240 characters or fewer.")
	private String address;

	@NotBlank(message = "Enter the five-digit Greek postal code.")
	@Pattern(regexp = "\\d{5}", message = "Postal code must contain exactly five digits.")
	private String postalCode;

	@NotBlank(message = "Enter the city or area.")
	@Size(max = 120, message = "City or area must be 120 characters or fewer.")
	private String cityArea;

	@NotBlank(message = "Enter the electricity supply number.")
	@Size(max = 64, message = "Supply number must be 64 characters or fewer.")
	private String supplyNumber;

	public String getFullName() { return fullName; }
	public void setFullName(String fullName) { this.fullName = fullName; }
	public String getAddress() { return address; }
	public void setAddress(String address) { this.address = address; }
	public String getPostalCode() { return postalCode; }
	public void setPostalCode(String postalCode) { this.postalCode = postalCode; }
	public String getCityArea() { return cityArea; }
	public void setCityArea(String cityArea) { this.cityArea = cityArea; }
	public String getSupplyNumber() { return supplyNumber; }
	public void setSupplyNumber(String supplyNumber) { this.supplyNumber = supplyNumber; }

}
