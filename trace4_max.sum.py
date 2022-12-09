import numpy as np
import pandas as pd
from operator import add
file1 = "/home/shruthi/Documents/criticality_and_sttram_logs/mcf/graph_log.txt"
path1="/home/shruthi/Documents/criticality_and_sttram_logs/mcf/"
total=0
counter=0
dl=[]
slack=[]
foundin=[]
for line in open(file1):
	line_field=line.split(',')
	total=total+1
	check1=int(line_field[4])#slack
	check2=line_field[3]#dl
	check3=int(line_field[5])#foundin
	if(check1==0):
		counter=counter+1
		dl.append(check2)
		slack.append(check1)
		foundin.append(check3)
print('total dls', total)
print('dl with slack=0', counter)
print('sanity check - dl list size', len(dl))
print('sanity check - slack list size', len(slack))
print('sanity check - foundin list size', len(foundin))
#remove duplicates in dl list
res= [*set(dl)]
print('dl size after duplicates removed', len(res))
counter1=0
counter2=0
counter3=0
counter4=0
case1=[]
case2=[]
case3=[]
case4=[]
array=np.array(dl)
for j in range (len(res)):
	ele = res[j]
	indices=np.where(array==ele)[0]
	#count=len(indices)
	for i in range(len(indices)):
		idx=indices[i]
		ele1=slack[idx]
		ele2=foundin[idx]
		if(ele1==0 and ele2==2):
			counter1=counter1+1
		if(ele1==0 and ele2==3):
			counter2=counter2+1
		if(ele1==0 and ele2==4):
			counter3=counter3+1
		if(ele1==0 and ele2==5):
			counter4=counter4+1
	case1.append(counter1)
	case2.append(counter2)
	case3.append(counter3)
	case4.append(counter4)
	counter1=0
	counter2=0
	counter3=0
	counter4=0
res_list=[]
res_list1=[]
res_list2=[]
for k in range (len(res)):
	res_list1=list(map(add, case1, case2))
for k in range (len(res)):
	res_list2=list(map(add, case3, case4))
for k in range (len(res)):
	res_list=list(map(add, res_list1,res_list2))	

dict={'1dl':res,'2case1':case1,'3case2':case2,'3case3':case3,'4case4':case4,'5sum':res_list}
df1 = pd.DataFrame(dict)
df1.to_excel(path1 + 'mcfdl' +'.xlsx')
#print(res_list)
res1=[]
maxsum=[]
for l in range (len(res_list)):
	x=int(res_list[l])
	#print('x=',x)
	if(x>10):
		res1.append(res[l])
		maxsum.append(res_list[l])
print('no. of dls with max sum >10 = ', len(res1))
print('dls with maxsum > 10', res1)
print('maxsum of selected dls', maxsum)	
	
			
		
