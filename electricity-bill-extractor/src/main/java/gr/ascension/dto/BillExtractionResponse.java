package gr.ascension.dto;

public class BillExtractionResponse {
	private String fullName;
	private String address;
	private String postalCode;
	private String cityArea;
	private String supplyNumber;
	private long responseTimeMs;
	private int inputTokens;
	private int outputTokens;
	private double estimatedCostEur;
	private String model;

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
	public long getResponseTimeMs() { return responseTimeMs; }
	public void setResponseTimeMs(long responseTimeMs) { this.responseTimeMs = responseTimeMs; }
	public int getInputTokens() { return inputTokens; }
	public void setInputTokens(int inputTokens) { this.inputTokens = inputTokens; }
	public int getOutputTokens() { return outputTokens; }
	public void setOutputTokens(int outputTokens) { this.outputTokens = outputTokens; }
	public double getEstimatedCostEur() { return estimatedCostEur; }
	public void setEstimatedCostEur(double estimatedCostEur) { this.estimatedCostEur = estimatedCostEur; }
	public String getModel() { return model; }
	public void setModel(String model) { this.model = model; }

}
