package com.voltcycle.service;

import com.voltcycle.model.*;
import com.voltcycle.repository.BatterySubmissionRepository;
import com.voltcycle.repository.CollectionCenterRepository;
import com.voltcycle.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
public class DataSeeder implements CommandLineRunner {
    private final UserRepository users;
    private final CollectionCenterRepository centers;
    private final BatterySubmissionRepository submissions;
    private final PasswordEncoder encoder;

    public DataSeeder(UserRepository users, CollectionCenterRepository centers,
                      BatterySubmissionRepository submissions, PasswordEncoder encoder) {
        this.users = users;
        this.centers = centers;
        this.submissions = submissions;
        this.encoder = encoder;
    }

    @Override
    public void run(String... args) {
        User admin = user("VoltCycle Admin", "admin@voltcycle.local", "AdminDemo123!", UserRole.ROLE_ADMIN);
        User maya = user("Maya Patel", "maya@voltcycle.local", "Collector123!", UserRole.ROLE_COLLECTOR);
        User liam = user("Liam D'Souza", "liam@voltcycle.local", "Collector123!", UserRole.ROLE_COLLECTOR);
        if (centers.count() == 0) seedCenters();
        if (submissions.count() == 0) seedSubmissions(maya, liam);
    }

    private User user(String name, String email, String password, UserRole role) {
        return users.findByEmail(email).orElseGet(() -> {
            User user = new User();
            user.setName(name);
            user.setEmail(email);
            user.setPassword(encoder.encode(password));
            user.setRole(role);
            user.setActive(true);
            return users.save(user);
        });
    }

    private void seedCenters() {
        centers.saveAll(List.of(
            center("Kalyan Green Battery Hub", "Shop 4, Murbad Road, near Kalyan Station", "Kalyan", "LI_ION,LEAD_ACID,NIMH,ALKALINE,BUTTON_CELL", 19.2437, 73.1355, "VC-KYN-2024-011", "+91 22 4100 1011"),
            center("Dombivli Eco-Recovery Centre", "MIDC Phase II, near Golavli", "Dombivli", "LI_ION,NIMH,ALKALINE,BUTTON_CELL", 19.2167, 73.0864, "VC-DOM-2024-018", "+91 22 4100 1018"),
            center("Thane Circularity Depot", "Eastern Express Highway, Wagle Estate", "Thane", "LI_ION,LEAD_ACID,NIMH,ALKALINE,BUTTON_CELL", 19.2183, 72.9781, "VC-THN-2024-026", "+91 22 4100 1026"),
            center("Mulund Battery Drop Point", "LBS Road, near Mulund Check Naka", "Mumbai", "LI_ION,NIMH,ALKALINE,BUTTON_CELL", 19.1726, 72.9565, "VC-MUL-2024-033", "+91 22 4100 1033"),
            center("BKC Resource Recovery Centre", "Plot C-14, G Block, Bandra Kurla Complex", "Mumbai", "LI_ION,LEAD_ACID,NIMH,ALKALINE,BUTTON_CELL", 19.0607, 72.8652, "VC-BKC-2024-041", "+91 22 4100 1041")
        ));
    }

    private CollectionCenter center(String name, String address, String city, String types,
                                    double lat, double lng, String license, String phone) {
        CollectionCenter center = new CollectionCenter();
        center.setCenterName(name);
        center.setAddress(address);
        center.setCity(city);
        center.setAcceptedTypes(types);
        center.setOperatingHours("Mon–Sat, 9:00 AM–6:00 PM");
        center.setContactPhone(phone);
        center.setLatitude(lat);
        center.setLongitude(lng);
        center.setAuthorizedLicenseCode(license);
        return center;
    }

    private void seedSubmissions(User maya, User liam) {
        List<CollectionCenter> allCenters = centers.findAll();
        seed("BAT-104827", "Ananya Rao", "9876543210", BatteryType.LI_ION, BatteryCondition.INTACT, 3, 1.35, HazardLevel.LOW, DisposalMethod.PICKUP_SCHEDULED, SubmissionStatus.SUBMITTED, null, allCenters.get(0));
        seed("BAT-205193", "Rohan Mehta", "9820012345", BatteryType.LEAD_ACID, BatteryCondition.INTACT, 1, 12.0, HazardLevel.LOW, DisposalMethod.PICKUP_SCHEDULED, SubmissionStatus.ASSIGNED, maya, allCenters.get(2));
        seed("BAT-307614", "Priya Nair", "9819023456", BatteryType.LI_ION, BatteryCondition.SWOLLEN, 1, 0.48, HazardLevel.HIGH, DisposalMethod.PICKUP_SCHEDULED, SubmissionStatus.ASSIGNED, liam, allCenters.get(1));
        seed("BAT-408925", "Kabir Shah", "9892034567", BatteryType.ALKALINE, BatteryCondition.INTACT, 12, 0.36, HazardLevel.LOW, DisposalMethod.DROP_OFF, SubmissionStatus.PENDING_VERIFICATION, maya, allCenters.get(0));
        seed("BAT-509136", "Meera Iyer", "9821034567", BatteryType.NIMH, BatteryCondition.DAMAGED, 4, 0.46, HazardLevel.MEDIUM, DisposalMethod.PICKUP_SCHEDULED, SubmissionStatus.PENDING_VERIFICATION, liam, allCenters.get(3));
        seed("BAT-610247", "Arjun Kulkarni", "9833045678", BatteryType.LI_ION, BatteryCondition.INTACT, 2, 0.92, HazardLevel.LOW, DisposalMethod.DROP_OFF, SubmissionStatus.RECYCLED, maya, allCenters.get(4));
        seed("BAT-711358", "Sara Fernandes", "9845056789", BatteryType.BUTTON_CELL, BatteryCondition.INTACT, 5, 0.05, HazardLevel.MEDIUM, DisposalMethod.DROP_OFF, SubmissionStatus.RECYCLED, liam, allCenters.get(2));
        seed("BAT-812469", "Dev Desai", "9867067890", BatteryType.LEAD_ACID, BatteryCondition.LEAKING, 1, 8.5, HazardLevel.CRITICAL, DisposalMethod.PICKUP_SCHEDULED, SubmissionStatus.SUBMITTED, null, allCenters.get(2));
    }

    private void seed(String code, String consumer, String phone, BatteryType type, BatteryCondition condition,
                      int quantity, double weight, HazardLevel hazard, DisposalMethod method, SubmissionStatus status,
                      User collector, CollectionCenter center) {
        BatterySubmission submission = new BatterySubmission();
        submission.setTrackingCode(code);
        submission.setConsumerName(consumer);
        submission.setConsumerPhone(phone);
        submission.setBatteryType(type);
        submission.setCondition(condition);
        submission.setQuantity(quantity);
        submission.setEstimatedWeightKg(weight);
        submission.setHazardLevel(hazard);
        submission.setSafeHandlingAdvice(hazard == HazardLevel.CRITICAL || hazard == HazardLevel.HIGH
            ? "DO NOT crush or puncture; isolate in a non-flammable container away from heat."
            : "Tape exposed terminals and deliver to an authorized collection facility.");
        submission.setEstimatedRecoverySummary(recovery(type, weight));
        submission.setDisposalMethod(method);
        submission.setPickupAddress(method == DisposalMethod.PICKUP_SCHEDULED ? center.getAddress() : null);
        submission.setPreferredDate(LocalDate.now().plusDays(2));
        submission.setStatus(status);
        submission.setAssignedCollector(collector);
        submission.setTargetCenter(center);
        if (status == SubmissionStatus.RECYCLED) submission.setRecycledAt(java.time.LocalDateTime.now().minusDays(1));
        submissions.save(submission);
    }

    private String recovery(BatteryType type, double weight) {
        return switch (type) {
            case LI_ION -> String.format("Lithium %.3f kg · Cobalt %.3f kg · Nickel %.3f kg", weight * .07, weight * .12, weight * .15);
            case LEAD_ACID -> String.format("Lead %.2f kg", weight * .65);
            case NIMH -> String.format("Nickel %.2f kg · Cobalt %.2f kg", weight * .30, weight * .05);
            case ALKALINE -> String.format("Zinc %.3f kg · Manganese %.3f kg", weight * .20, weight * .25);
            case BUTTON_CELL, UNKNOWN -> String.format("Lithium %.3f kg · Zinc %.3f kg", weight * .08, weight * .12);
        };
    }
}
