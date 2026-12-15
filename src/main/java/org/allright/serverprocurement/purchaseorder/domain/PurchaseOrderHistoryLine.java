package org.allright.serverprocurement.purchaseorder.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

// Embeddable: 스스로 식별되는 대상이 아닌 다른 엔티티에 속한 값의 모임이다.
// 자기 id와 레포지토리가 없고, 부모 id를 FK로 가진 컬렉션 테이블에 저장된다.
// 소유한 엔티티를 따라가며, 부모가 지워지면 같이 사라진다.
// 혼자 조회할 일도 없으므로 밖에서 참조할 수 없다.

@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class PurchaseOrderHistoryLine {

    @Column(nullable = false)
    private int lineNo;

    @Column(nullable = false, length = 50)
    private String sku;

    @Column(nullable = false, length = 100)
    private String itemName;

    @Column(nullable = false)
    private int quantity;
}
