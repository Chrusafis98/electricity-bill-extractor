package gr.ascension.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import gr.ascension.model.ElectricityBill;

public interface ElectricityBillRepository extends JpaRepository<ElectricityBill, Long> {
}
