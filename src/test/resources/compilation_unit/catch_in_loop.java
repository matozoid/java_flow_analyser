import java.io.IOException;

class X {
    void a() {
        while (a < 9) {
            try {
                throw new RuntimeException();
            } catch (RuntimeException e) {
                if (a == 1)
                    continue;
                a = 5;
            } finally {
                a = 6;
            }
            a = 7;
        }
    }
}
/* expected:
4    START  -> 5
5    CHOICE -> end or 7 (cond: 5:16)
7    THROW  -> 9
9    CHOICE -> 11 or 10 (cond: 9:21)
11   STEP   -> 13
10   CONTIN -> 13
13   STEP   -> 15
13   STEP   -> 5
15   STEP   -> 5
*/