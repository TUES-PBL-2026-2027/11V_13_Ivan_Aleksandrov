package com.intermond.domain;

/** A change an employee described. Id is null for a new entry. Only the details of its kind are set. */
public record FleetChange(OfferKind kind, Integer id, LoadDetails load, TruckDetails truck) {}
