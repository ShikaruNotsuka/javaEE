package uy.cargauy.common.dto;

import java.io.Serializable;
import java.math.BigDecimal;

public class TripDto implements Serializable {

	private static final long serialVersionUID = 1L;

    private Long id;
    private String status;
    private GuideRef guide;
    private VehicleRef vehicle;
    private DriverRef driver;
    
    public TripDto() {
    	
    }      

    public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public String getStatus() {
		return status;
	}

	public void setStatus(String status) {
		this.status = status;
	}

	public GuideRef getGuide() {
		return guide;
	}

	public void setGuide(GuideRef guide) {
		this.guide = guide;
	}

	public VehicleRef getVehicle() {
		return vehicle;
	}

	public void setVehicle(VehicleRef vehicle) {
		this.vehicle = vehicle;
	}

	public DriverRef getDriver() {
		return driver;
	}

	public void setDriver(DriverRef driver) {
		this.driver = driver;
	}

    public static class GuideRef implements Serializable {
		private static final long serialVersionUID = 1L;
        private Long id;
        private String origin;
        private String destination;
        private String clientIndustry;
        private BigDecimal cargoVolume;
        private String guideAt;

        public GuideRef() {
        }

        public GuideRef(Long id, String origin, String destination, String clientIndustry, BigDecimal cargoVolume, String guideAt) {
            this.id = id;
            this.origin = origin;
            this.destination = destination;
            this.clientIndustry = clientIndustry;
            this.cargoVolume = cargoVolume;
            this.guideAt = guideAt;
        }        
        
        public Long getId() {
			return id;
		}
		public String getOrigin() {
			return origin;
		}
		public String getDestination() {
			return destination;
		}
		public String getClientIndustry() {
			return clientIndustry;
		}
		public BigDecimal getCargoVolume() {
			return cargoVolume;
		}
		public String getGuideAt() {
			return guideAt;
		}
    }

    public static class VehicleRef implements Serializable {
		private static final long serialVersionUID = 1L;
		private Long id;
        private String plate;
        
        public VehicleRef() {
        }

        public VehicleRef(Long id, String plate) {
            this.id = id;
            this.plate = plate;
        }
        
        public Long getId() {
			return id;
		}
		public String getPlate() {
			return plate;
		}

    }

    public static class DriverRef implements Serializable {
		private static final long serialVersionUID = 1L;
        private Long id;
        private String name;
        private String email;
        private String nationalId;
        private Boolean active;
        
        public DriverRef() {
        }

        public DriverRef(Long id, String name) {
            this.id = id;
            this.name = name;
            this.email = name;
        }

        public DriverRef(Long id, String name, String email, String nationalId, Boolean active) {
            this.id = id;
            this.name = name;
            this.email = email;
            this.nationalId = nationalId;
            this.active = active;
        }

		public Long getId() {
			return id;
		}
		public String getName() {
			return name;
		}
		public String getEmail() {
			return email;
		}
		public String getNationalId() {
			return nationalId;
		}
		public String getDocument() {
			return nationalId;
		}
		public Boolean getActive() {
			return active;
		}
    }
}
