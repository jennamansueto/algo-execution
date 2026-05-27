package com.sellside.algo.venue;

import com.sellside.algo.model.Instrument;
import com.sellside.algo.model.Venue;

import java.util.ArrayList;
import java.util.List;

/**
 * Routes child orders to appropriate venues based on configured weights
 * and available liquidity.
 */
public class VenueRouter {

    private final List<VenueAllocation> allocations;

    public VenueRouter(List<VenueAllocation> allocations) {
        this.allocations = new ArrayList<>(allocations);
    }

    public List<VenueOrder> routeSlice(long totalSliceQty, Instrument instrument) {
        List<VenueOrder> orders = new ArrayList<>();
        long allocated = 0;

        for (int i = 0; i < allocations.size(); i++) {
            VenueAllocation alloc = allocations.get(i);
            long qty;
            if (i == allocations.size() - 1) {
                qty = totalSliceQty - allocated;
            } else {
                qty = Math.round(totalSliceQty * alloc.weight());
            }
            if (qty > 0) {
                orders.add(new VenueOrder(alloc.venue(), qty));
                allocated += qty;
            }
        }

        return orders;
    }

    public VenueGateway getGateway(String venueId) {
        return allocations.stream()
                .filter(a -> a.venue().getId().equals(venueId))
                .map(VenueAllocation::gateway)
                .findFirst()
                .orElse(null);
    }

    public List<VenueAllocation> getAllocations() {
        return allocations;
    }

    public record VenueAllocation(Venue venue, double weight, VenueGateway gateway) {}

    public record VenueOrder(Venue venue, long quantity) {}
}
