void x() {
    while (a < 9) {
        try {
            if (a == 1)
                break;
            continue;
        } catch (RuntimeException e) {
        }
        a = 1;
    }
    a = 2;
}
/* expected:
1    START  -> 2
2    CHOICE -> 11 or 4 (cond: 2:12)
11   STEP   -> end
4    CHOICE -> 6 or 5 (cond: 4:17)
6    CONTIN -> 2
5    BREAK  -> 11
*/