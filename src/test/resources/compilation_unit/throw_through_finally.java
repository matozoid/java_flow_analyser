import java.io.IOException;

class X {
    void a() {
        try {
            try {
                if (a == 1)
                    throw new IOException();
                throw new RuntimeException();
            } catch (IOException e) {
                throw new Exception();
            } finally {
                a = 1;
            }
        } catch (RuntimeException e) {
            a = 2;
        } finally {
            a = 3;
        }
        a = 4;
    }
}
/* expected:
4    START  -> 7
7    CHOICE -> 9 or 8 (cond: 7:21)
9    THROW  -> 13
8    THROW  -> 11
13   STEP   -> 16
11   THROW  -> 13
16   STEP   -> 18
13   STEP   -> 18
18   STEP   -> 20
18   STEP   -> end
20   STEP   -> end
*/