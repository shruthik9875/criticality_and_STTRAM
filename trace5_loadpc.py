import numpy as np
import pandas as pd
file1 = "/home/shruthi/Documents/criticality_and_sttram_logs/xalancbmk/e0.txt"
loadaddr=[]
type=[]
total=0
for line in open(file1):
	line_field=line.split()
	total=total+1
	addr=line_field[2]
	#print( addr)
	ldst=line_field[3]
	#print( ldst)
	loadaddr.append(addr)
	type.append(ldst)
print("total lines in file", total)
print("length of loadaddr", len(loadaddr))
print("length of type", len(type))
res= [*set(loadaddr)]
print('load addr size after duplicates removed', len(res))
print("mem addresses", res)


array=np.array(loadaddr)
counts=[]
for j in range (len(res)):
	ele = res[j]
	indices=np.where(array==ele)[0]
	size = len(indices)
	counts.append(size)
print("occurrences",counts)
list_sum=sum(counts)
print('sanity check', list_sum)	
