package com.intermond.service;

import com.intermond.domain.Load;
import com.intermond.domain.LoadDetails;
import com.intermond.domain.Role;
import com.intermond.domain.Truck;
import com.intermond.domain.TruckDetails;
import com.intermond.repository.LoadRepository;
import com.intermond.repository.TruckRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Our loads and trucks, as employees edit them. A save is refused if someone else saved in between. */
@Service
public class FleetService {

    private static final String CHANGED = "Someone changed this at the same time. Open it again to see the change.";

    private final LoadRepository loads;
    private final TruckRepository trucks;
    private final UserService userService;

    public FleetService(LoadRepository loads, TruckRepository trucks, UserService userService) {
        this.loads = loads;
        this.trucks = trucks;
        this.userService = userService;
    }

    public List<Load> loads() {
        return loads.findAll();
    }

    public List<Truck> trucks() {
        return trucks.findAll();
    }

    public Load load(int id) {
        return loads.findById(id).orElseThrow(NotFoundException::new);
    }

    public Truck truck(int id) {
        return trucks.findById(id).orElseThrow(NotFoundException::new);
    }

    /** A null id makes a new load. */
    @Transactional
    public void saveLoad(Integer id, Integer version, LoadDetails details, String by) {
        if (id == null) {
            loads.save(new Load(details, by));
            return;
        }
        Load load = load(id);
        if (!Objects.equals(version, load.getVersion())) {
            throw new RefusedException(CHANGED);
        }
        load.update(details, by);
        loads.save(load);
    }

    /** A null id makes a new truck. A plate that another truck has is refused. */
    @Transactional
    public void saveTruck(Integer id, Integer version, TruckDetails details, String by) {
        String plate = normalized(details.plate());
        boolean taken = trucks.findAll().stream()
                .anyMatch(t -> !t.getId().equals(id) && normalized(t.getDetails().plate()).equals(plate));
        if (taken) {
            throw new RefusedException("Another truck has this plate.");
        }
        if (id == null) {
            trucks.save(new Truck(details, by));
            return;
        }
        Truck truck = truck(id);
        if (!Objects.equals(version, truck.getVersion())) {
            throw new RefusedException(CHANGED);
        }
        truck.update(details, by);
        trucks.save(truck);
    }

    @Transactional
    public void setTarget(String entraOid, int loadId, BigDecimal target) {
        userService.require(entraOid, Role.CLIENT_ADMIN);
        if (target == null || target.signum() <= 0) {
            throw new RefusedException("The target price must be above 0.");
        }
        Load load = load(loadId);
        load.setTargetPrice(target);
        loads.save(load);
    }

    private static String normalized(String plate) {
        return plate.replace(" ", "").toUpperCase();
    }
}
