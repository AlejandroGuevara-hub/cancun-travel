package com.cancuntravel.app.domain;
import java.time.LocalDateTime;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
@Entity
public class TravelEvent {
	@Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
	@NotBlank(message="Indica el evento") @Size(max=200) @Column(nullable=false) private String description;
	@NotNull(message="Indica la fecha y hora") @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) @Column(nullable=false) private LocalDateTime eventAt;
	@Column(nullable=false) private String guide;
	@ManyToOne(fetch=FetchType.EAGER) private Trip trip;
	@Column(nullable=false) private boolean tripCompleted = false;
	public Long getId(){return id;} public String getDescription(){return description;} public void setDescription(String v){description=v;}
	public LocalDateTime getEventAt(){return eventAt;} public void setEventAt(LocalDateTime v){eventAt=v;}
	public String getGuide(){return guide;} public void setGuide(String v){guide=v;}
	public Trip getTrip(){return trip;} public void setTrip(Trip v){trip=v;}
	public boolean isTripCompleted(){return tripCompleted;} public void setTripCompleted(boolean v){tripCompleted=v;}
}
