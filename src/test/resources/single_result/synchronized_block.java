void x() {
    synchronized (this) {
        if (a == 1)
            return;
        a = 1;
    }
    a = 2;
}
/* expected:
1    START  -> 2
2    STEP   -> 3
3    CHOICE -> 5 or 4 (cond: 3:13)
5    STEP   -> 7
4    RETURN -> end
7    STEP   -> end
*/