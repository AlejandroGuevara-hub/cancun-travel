package com.cancuntravel.app.domain;

import java.math.BigDecimal;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;

@Entity
public class TravelPlan {
	@Id @GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	@NotBlank(message = "Indica el nombre")
	@Size(max = 120)
	@Column(nullable = false)
	private String name;
	@NotBlank(message = "Indica el destino")
	@Size(max = 120)
	@Column(nullable = false)
	private String destination;
	@NotBlank(message = "Agrega una descripción")
	@Size(max = 1000)
	@Column(nullable = false, length = 1000)
	private String description;
	@NotNull(message = "Indica el precio")
	@DecimalMin(value = "0.01", message = "El precio debe ser mayor a cero")
	@Digits(integer = 9, fraction = 2)
	@Column(nullable = false, precision = 11, scale = 2)
	private BigDecimal price;
	@ManyToOne(fetch = FetchType.EAGER)
	private Discount discount;
	@Column(nullable = false)
	private boolean active = true;

	public Long getId() { return id; }
	public String getName() { return name; }
	public void setName(String name) { this.name = name; }
	public String getDestination() { return destination; }
	public void setDestination(String destination) { this.destination = destination; }
	public String getDescription() { return description; }
	public void setDescription(String description) { this.description = description; }
	public BigDecimal getPrice() { return price; }
	public void setPrice(BigDecimal price) { this.price = price; }
	public Discount getDiscount() { return discount; }
	public void setDiscount(Discount discount) { this.discount = discount; }
	public boolean isActive() { return active; }
	public void setActive(boolean active) { this.active = active; }
	public BigDecimal getFinalPrice() {
		if (discount == null || !discount.isActive() || discount.getPercentage() == null) return price;
		BigDecimal factor = BigDecimal.ONE.subtract(discount.getPercentage().divide(new BigDecimal("100")));
		return price.multiply(factor).max(BigDecimal.ZERO).setScale(2, java.math.RoundingMode.HALF_UP);
	}
}
