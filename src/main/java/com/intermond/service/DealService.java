package com.intermond.service;

import com.intermond.domain.Deal;
import com.intermond.domain.DealStatus;
import com.intermond.domain.Load;
import com.intermond.domain.LoadDetails;
import com.intermond.domain.LoadStatus;
import com.intermond.domain.Offer;
import com.intermond.domain.OfferDetails;
import com.intermond.domain.OfferKind;
import com.intermond.domain.Role;
import com.intermond.domain.Truck;
import com.intermond.domain.TruckStatus;
import com.intermond.domain.User;
import com.intermond.port.MailClient;
import com.intermond.repository.DealRepository;
import com.intermond.repository.LoadRepository;
import com.intermond.repository.OfferRepository;
import com.intermond.repository.TruckRepository;
import com.intermond.repository.UserRepository;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** From a clicked offer to an agreed deal. Prices and the email are checked here, not in the pages. */
@Service
public class DealService {

    private final DealRepository deals;
    private final OfferRepository offers;
    private final LoadRepository loads;
    private final TruckRepository trucks;
    private final UserRepository users;
    private final CompanyService companies;
    private final TeamService team;
    private final UserService userService;
    private final MailClient mailbox;

    public DealService(DealRepository deals, OfferRepository offers, LoadRepository loads, TruckRepository trucks,
            UserRepository users, CompanyService companies, TeamService team, UserService userService,
            MailClient mailbox) {
        this.deals = deals;
        this.offers = offers;
        this.loads = loads;
        this.trucks = trucks;
        this.users = users;
        this.companies = companies;
        this.team = team;
        this.userService = userService;
        this.mailbox = mailbox;
    }

    /** A load offer needs one of our free trucks; a truck offer needs one of our open loads. */
    @Transactional
    public Deal start(String entraOid, int offerId, Integer truckId, Integer loadId) {
        User user = users.findByEntraOid(entraOid).orElseThrow(NotFoundException::new);
        Offer offer = offers.findById(offerId).orElseThrow(NotFoundException::new);
        if (offer.isDismissed() || deals.findActive().stream().anyMatch(d -> d.getOffer().getId().equals(offerId))) {
            throw new RefusedException("This offer is no longer free.");
        }
        Truck truck = null;
        Load load = null;
        if (offer.getDetails().kind() == OfferKind.LOAD) {
            truck = truckId == null ? null : truck(truckId);
            if (truck == null || truck.getDetails().status() != TruckStatus.FREE) {
                throw new RefusedException("Choose a free truck of ours.");
            }
        } else {
            load = loadId == null ? null : load(loadId);
            if (load == null || load.getDetails().status() != LoadStatus.OPEN) {
                throw new RefusedException("Choose an open load of ours.");
            }
        }
        String subject = OfferMail.subject(offer, load);
        String draft = OfferMail.body(offer, load, truck, companies.ourCompany().orElse(null), user.getDisplayName());
        return deals.save(new Deal(offer, load, truck, user, subject, draft));
    }

    public Deal find(int id) {
        return deals.findWithAllById(id).orElseThrow(NotFoundException::new);
    }

    public List<Deal> active() {
        return deals.findActive();
    }

    /** Refused if a price in the text is not close enough to the target, or if the text was sent already. */
    @Transactional
    public void send(String entraOid, int id, String text) {
        Deal deal = find(id);
        if (deal.getStatus() == DealStatus.DROPPED) {
            throw new RefusedException("This deal is dropped.");
        }
        String to = deal.getOffer().getDetails().email();
        if (!StringUtils.hasText(to)) {
            throw new RefusedException("The offer has no email address.");
        }
        if (!StringUtils.hasText(text)) {
            throw new RefusedException("The email is empty.");
        }
        if (text.equals(deal.getSentText())) {
            throw new RefusedException("This email was already sent.");
        }
        int tolerance = team.tolerance();
        for (BigDecimal price : Prices.in(text)) {
            if (!deal.allows(price, tolerance)) {
                if (deal.getTargetPrice() == null) {
                    throw new RefusedException("A client-admin must set the target price first.");
                }
                throw new RefusedException(plain(price) + " EUR is too far from the target price.");
            }
        }
        deal.sent(text);
        deals.saveAndFlush(deal);
        mailbox.send(entraOid, to, deal.getSubject(), text);
    }

    @Transactional
    public void agree(int id, BigDecimal price) {
        Deal deal = changeable(id);
        deal.agreeOn(price, team.tolerance());
        if (deal.getStatus() == DealStatus.AGREED) {
            assign(deal);
        }
        deals.save(deal);
    }

    @Transactional
    public void setTarget(String entraOid, int id, BigDecimal price) {
        userService.require(entraOid, Role.CLIENT_ADMIN);
        Deal deal = changeable(id);
        if (price == null || price.signum() <= 0) {
            throw new RefusedException("The target price must be above 0.");
        }
        DealStatus before = deal.getStatus();
        deal.setTarget(price, team.tolerance());
        if (before == DealStatus.PRICE_CHECK && deal.getStatus() == DealStatus.AGREED) {
            assign(deal);
        }
        deals.save(deal);
    }

    @Transactional
    public void approve(String entraOid, int id) {
        userService.require(entraOid, Role.CLIENT_ADMIN);
        Deal deal = priceCheck(id);
        deal.approve();
        assign(deal);
        deals.save(deal);
    }

    @Transactional
    public void reject(String entraOid, int id) {
        userService.require(entraOid, Role.CLIENT_ADMIN);
        Deal deal = priceCheck(id);
        deal.reject();
        deals.save(deal);
    }

    @Transactional
    public void drop(int id) {
        Deal deal = changeable(id);
        deal.drop();
        deals.save(deal);
    }

    private Deal changeable(int id) {
        Deal deal = find(id);
        if (deal.getStatus() == DealStatus.AGREED || deal.getStatus() == DealStatus.DROPPED) {
            throw new RefusedException("This deal can no longer change.");
        }
        return deal;
    }

    private Deal priceCheck(int id) {
        Deal deal = find(id);
        if (deal.getStatus() != DealStatus.PRICE_CHECK) {
            throw new RefusedException("Only a deal with a price to check can be approved or sent back.");
        }
        return deal;
    }

    /** Our truck becomes busy. Our load becomes assigned; a board load is first made from the offer. */
    private void assign(Deal deal) {
        String by = deal.getUser().getDisplayName();
        Truck truck = deal.getTruck();
        Load load = deal.getLoad();
        if (truck != null) {
            if (truck.getDetails().status() != TruckStatus.FREE) {
                throw new RefusedException("Our truck is no longer free.");
            }
            truck.update(truck.getDetails().with(TruckStatus.BUSY), by);
            trucks.save(truck);
            if (load == null) {
                OfferDetails d = deal.getOffer().getDetails();
                LoadDetails details = new LoadDetails(d.company(), false, d.origin(), d.destination(), d.availableOn(),
                        d.weightKg(), LoadStatus.ASSIGNED, null);
                deal.setLoad(loads.save(new Load(details, by)));
            }
            return;
        }
        if (load.getDetails().status() != LoadStatus.OPEN) {
            throw new RefusedException("Our load is no longer open.");
        }
        load.update(load.getDetails().with(LoadStatus.ASSIGNED), by);
        loads.save(load);
    }

    private Truck truck(int id) {
        return trucks.findById(id).orElseThrow(NotFoundException::new);
    }

    private Load load(int id) {
        return loads.findById(id).orElseThrow(NotFoundException::new);
    }

    private static String plain(BigDecimal amount) {
        return amount.stripTrailingZeros().toPlainString();
    }
}
