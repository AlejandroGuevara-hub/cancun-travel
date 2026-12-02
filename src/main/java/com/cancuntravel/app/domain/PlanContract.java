package com.cancuntravel.app.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
public class PlanContract {
	@Id @GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	@ManyToOne(optional = false, fetch = FetchType.EAGER)
	private TravelPlan plan;
	@Column(nullable = false)
	private String username;
	@Column(nullable = false, precision = 11, scale = 2)
	private BigDecimal finalPrice;
	@Column(nullable = false)
	private LocalDateTime createdAt;
	@Column(length = 40)
	private String discountCode;

	protected PlanContract() {}
	public PlanContract(TravelPlan plan, String username, BigDecimal finalPrice, String discountCode) {
		this.plan = plan; this.username = username; this.finalPrice = finalPrice; this.discountCode = discountCode; this.createdAt = LocalDateTime.now();
	}
	public Long getId() { return id; }
	public TravelPlan getPlan() { return plan; }
	public String getUsername() { return username; }
	public BigDecimal getFinalPrice() { return finalPrice; }
	public LocalDateTime getCreatedAt() { return createdAt; }
	public String getDiscountCode() { return discountCode; }
}
