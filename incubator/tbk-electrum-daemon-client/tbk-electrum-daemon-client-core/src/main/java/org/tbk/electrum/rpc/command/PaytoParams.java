package org.tbk.electrum.rpc.command;

import lombok.Builder;
import lombok.NonNull;
import lombok.ToString;
import lombok.Value;

@Value
@Builder
public class PaytoParams {

    @NonNull
    String destination;

    @NonNull
    String amount;

    String fee;

    String feeRate;

    String fromAddress;

    Object fromCoins;

    String changeAddress;

    Boolean noCheck;

    Boolean unsigned;

    Boolean addTransaction;

    Boolean replaceByFee;

    Long locktime;

    String walletPath;

    @ToString.Exclude
    String password;
}