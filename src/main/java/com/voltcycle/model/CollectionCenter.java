package com.voltcycle.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Getter
@Setter
@NoArgsConstructor
public class CollectionCenter {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private String centerName;
    @Column(nullable = false, length = 500)
    private String address;
    @Column(nullable = false)
    private String city;
    @Column(nullable = false, length = 200)
    private String acceptedTypes;
    private String operatingHours;
    private String contactPhone;
    private Double latitude;
    private Double longitude;
    @Column(nullable = false)
    private String authorizedLicenseCode;
}
