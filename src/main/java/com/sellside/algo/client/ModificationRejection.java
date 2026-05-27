package com.sellside.algo.client;

public class ModificationRejection {

    private final ClientModification modification;
    private final String reasonCode;
    private final String reasonDetail;

    public ModificationRejection(ClientModification modification, String reasonCode, String reasonDetail) {
        this.modification = modification;
        this.reasonCode = reasonCode;
        this.reasonDetail = reasonDetail;
    }

    public ClientModification getModification() {
        return modification;
    }

    public String getReasonCode() {
        return reasonCode;
    }

    public String getReasonDetail() {
        return reasonDetail;
    }

    @Override
    public String toString() {
        return String.format("ModificationRejection{code=%s, detail='%s'}", reasonCode, reasonDetail);
    }
}
