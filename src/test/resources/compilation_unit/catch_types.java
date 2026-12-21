import java.io.IOException;

class X {
    void a() {
        try {
            if (a == 1)
                throw new RuntimeException();
            if (a == 2)
                throw new IOException();
            throw new Throwable();
        } catch (IllegalStateException | IOException e) {
            a = 1;
        } catch (Exception e) {
            a = 2;
        }
    }
}
/* expected:
4    START  -> 6
6    CHOICE -> 8 or 7 (cond: 6:17)
8    CHOICE -> 10 or 9 (cond: 8:17)
7    THROW  -> 14
10   THROW  -> end
9    THROW  -> 12
14   STEP   -> end
12   STEP   -> end
*/