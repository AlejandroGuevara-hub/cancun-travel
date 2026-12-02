package com.cancuntravel.app.domain;

import java.math.BigDecimal;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;

@Entity
public class Discount {
	@Id @GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	@NotBlank(message = "Indica el código")
	@Size(max = 40)
	@Column(nullable = false, unique = true)
	private String code;
	@NotBlank(message = "Indica la descripción")
	@Size(max = 200)
	@Column(nullable = false)
	private String description;
	@NotNull(message = "Indica el porcentaje")
	@DecimalMin(value = "0.01", message = "El descuento debe ser mayor a 0")
	@DecimalMax(value = "100.00", message = "El descuento no puede ser mayor a 100")
	@Digits(integer = 3, fraction = 2)
	@Column(nullable = false, precision = 5, scale = 2)
	private BigDecimal percentage;
	@Column(nullable = false)
	private boolean active = true;

	public Long getId() { return id; }
	public String getCode() { return code; }
	public void setCode(String code) { this.code = code; }
	public String getDescription() { return description; }
	public void setDescription(String description) { this.description = description; }
	public BigDecimal getPercentage() { return percentage; }
	public void setPercentage(BigDecimal percentage) { this.percentage = percentage; }
	public boolean isActive() { return active; }
	public void setActive(boolean active) { this.active = active; }
}
