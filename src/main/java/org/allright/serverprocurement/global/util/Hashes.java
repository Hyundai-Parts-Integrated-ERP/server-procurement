package org.allright.serverprocurement.global.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

// 멱등성 (Idempotency)
//      멱등성은 같은 일을 여러 번 해도 결과가 한 번 한 것과 같다는 성질이다.
//      예를 들어, 엘리베이터 버튼 10번을 눌러도, 엘리베이터는 한 번만 오는 것과 같다.
// 멱등성 키(IdempotencyKey)는 이 성질을 만들기 위한 요청서이다.
//      프론트가 PO 등록 화면을 열 때, UUID과 같은 랜덤 문자열을 하나 만든다.
//      저장 버튼을 몇 번 누르든, 같은 문자열 키를 헤더에 실어 보낸다.
//      서버는 이 문자열을 함께 저장하여 idempotency_key 컬럼으로 저장한다.
//      그러면 서버는 이후에 헤더에 동일한 문자열이 보이면 이전에 만든 PO를
//      그대로 돌려주고, 아니라면 정상적으로 PO를 생성하게 된다.
// 그러나 UUID 문자열만 있다면 다음과 같은 실수를 잡지 못 한다.
//      예를 들어, 첫 발주를 저장한 뒤, 화면을 닫지 않고 내용만 바꿔서
//      다시 저장한다고 해보자. 그때 UUID는 변경되지 않으므로 서버도 동일한
//      idempotencyKey라고 판별한다. 때문에 이후 정정 내용은 반영되지 않는다.

// 해시 (Hash)
//      멱등성 키와 함께, 요청 내용의 지문까지 함께 판단하기 위해 사용한다.
//      같은 멱등성 키 요청이 왔을 때, 이 지문까지 동일하면 같은 요청으로 받아들이고,
//      지문만이 다르다면 idempotencyKey를 잘 못 사용한거니 예외를 발생시킨다.
//      이 지문을 만드는 방법이 해시이다.
// SHA-256: 길이가 얼마든 입력을 받아서 고정된 길이의 짧은 문자열로 바꿔주는 해시 함수이다.
//      가장 널리 사용되는 해시 함수이다. 결과가 항상 256비트 = 16진수 = 64글자이다.
//      입력이 같으면 결과도 항상 같다. 또한, 결과만 보고 원래 입력을 알 수 없다.

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Hashes {

    public static String sha256(String value) {
        try {
            byte[] hashed = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
