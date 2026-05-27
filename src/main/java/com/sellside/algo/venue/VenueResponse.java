package com.sellside.algo.venue;

public class VenueResponse {

    public enum ResponseType {
        ACK,
        CANCEL_ACK,
        EXECUTION_REPORT,
        REJECT,
        TIMEOUT
    }

    public enum ExecType {
        FILL,
        PARTIAL_FILL
    }

    private final String venueId;
    private final String orderId;
    private final ResponseType type;
    private final ExecType execType;
    private final long fillQty;
    private final double fillPrice;
    private final long cumulativeQty;
    private final String rejectReason;

    private VenueResponse(Builder builder) {
        this.venueId = builder.venueId;
        this.orderId = builder.orderId;
        this.type = builder.type;
        this.execType = builder.execType;
        this.fillQty = builder.fillQty;
        this.fillPrice = builder.fillPrice;
        this.cumulativeQty = builder.cumulativeQty;
        this.rejectReason = builder.rejectReason;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getVenueId() {
        return venueId;
    }

    public String getOrderId() {
        return orderId;
    }

    public ResponseType getType() {
        return type;
    }

    public ExecType getExecType() {
        return execType;
    }

    public long getFillQty() {
        return fillQty;
    }

    public double getFillPrice() {
        return fillPrice;
    }

    public long getCumulativeQty() {
        return cumulativeQty;
    }

    public String getRejectReason() {
        return rejectReason;
    }

    @Override
    public String toString() {
        return String.format("VenueResponse{venue=%s, order=%s, type=%s, fillQty=%d}", venueId, orderId, type, fillQty);
    }

    public static class Builder {
        private String venueId;
        private String orderId;
        private ResponseType type;
        private ExecType execType;
        private long fillQty;
        private double fillPrice;
        private long cumulativeQty;
        private String rejectReason;

        public Builder venueId(String venueId) { this.venueId = venueId; return this; }
        public Builder orderId(String orderId) { this.orderId = orderId; return this; }
        public Builder type(ResponseType type) { this.type = type; return this; }
        public Builder execType(ExecType execType) { this.execType = execType; return this; }
        public Builder fillQty(long fillQty) { this.fillQty = fillQty; return this; }
        public Builder fillPrice(double fillPrice) { this.fillPrice = fillPrice; return this; }
        public Builder cumulativeQty(long cumulativeQty) { this.cumulativeQty = cumulativeQty; return this; }
        public Builder rejectReason(String rejectReason) { this.rejectReason = rejectReason; return this; }

        public VenueResponse build() {
            return new VenueResponse(this);
        }
    }
}
