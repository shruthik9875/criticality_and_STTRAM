import numpy as np
import pandas as pd
file1 = "/home/shruthi/Documents/criticality_and_sttram_logs/xalancbmk/e1.txt"
loadaddr=[]
type=[]
total=0
for line in open(file1):
	line_field=line.split()
	total=total+1
	addr=line_field[1]
	#print( addr)
	ldst=line_field[2]
	#print( ldst)
	loadaddr.append(addr)
	type.append(ldst)
print("total lines in file", total)
print("length of loadaddr", len(loadaddr))
print("length of type", len(type))
res= [*set(loadaddr)]
print('load addr size after duplicates removed', len(res))
print("mem addresses", res)

